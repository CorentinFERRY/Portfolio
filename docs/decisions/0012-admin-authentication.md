# 0012 - Admin authentication

Date: 2026-11-29
Status: Accepted (groups B and C of slice 9; groups D and E complete this note)

## Context

Slice 9 lets the single admin sign in. Group B verifies the JWT that the
browser sends back in the `__Host-portfolio_auth` cookie. Group C issues that
cookie (login), protects state-changing requests with a CSRF cookie, adds the
logout and rotates the CSRF token.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Observations come from the Spring Security 7.1.1 and Spring
Boot 4.1.1 jars and sources, read before any code was written.

## Decisions

### Token verification

- HS256 only, with `NimbusJwtDecoder.withSecretKey(...).macAlgorithm(HS256)`.
  Nimbus then selects a key only when the header announces HS256 (`OBSERVE`,
  `SingleKeyJWSKeySelector`), so `none`, HS512 (even signed with the same
  secret) and RS256 are rejected before any signature check. An unsigned
  `PlainJWT` is refused by `NimbusJwtDecoder.decode` itself.
- Spring disables the claim checks of Nimbus (`OBSERVE`, empty
  `JWTClaimsSetVerifier`); every claim rule below is a Spring validator.
- Validators: `JwtTimestampValidator(Duration.ZERO)` with the injected `Clock`
  and `setAllowEmptyExpiryClaim(false)`, `JwtIssuerValidator("portfolio-backend")`,
  and `sub` equal to the configured admin username.
- Clock skew 0 instead of Spring's 60 s: the same process issues and checks
  the token, so there is no drift between machines to absorb, and 60 s would
  extend every token by as much.
- `exp` is required: by default `JwtTimestampValidator` accepts a token
  without `exp` (`OBSERVE`, `allowEmptyExpiryClaim = true`), which would never
  expire.

### Cookie only, read on protected paths only

- `AuthCookieTokenResolver` reads the cookie and never the `Authorization`
  header: a valid token in a `Bearer` header is ignored (401), and an invalid
  header next to a valid cookie changes nothing.
- The cookie is read on `GET /api/auth/me` and `/api/admin/**` only, through a
  single `RequestMatcher` shared with the authorization rule. A browser sends
  the cookie to every path; a stale cookie must never turn a public request
  into a 401.
- Two auth cookies in one request are rejected (401): one of them may have
  been planted by a sibling site (cookie tossing).

### Manual wiring instead of the oauth2ResourceServer DSL

`BearerTokenAuthenticationFilter` is built by hand and added with
`http.addFilter(...)`. The DSL is not used, for two reasons (`OBSERVE`,
bytecode of `OAuth2ResourceServerConfigurer`):

- its `init` calls `csrf.ignoringRequestMatchers(BearerTokenRequestMatcher)`,
  which matches every request where the resolver finds a token. With a cookie
  resolver, every authenticated state-changing request would skip CSRF, the
  exact attack a cookie exposes. `ignoringRequestMatchers` only adds
  exclusions, so this one cannot be removed;
- it registers its entry point for a broad matcher (`X-Requested-With`,
  non-HTML media types, `*/*`), which would turn the 403 of denied public
  routes into a 401.

`AdminPathSecurityTest` guards the first point: a POST with a valid cookie and
no CSRF token is 403, and the same POST with a CSRF token is 200.

The `ProviderManager` around `JwtAuthenticationProvider` is local to the
filter, not a bean, so Spring Security never adopts it as the global
authentication manager the login of group C will use. The `JwtDecoder` is a
bean; its presence disables Boot's in-memory default user (`OBSERVE`,
`UserDetailsServiceAutoConfiguration` is `@ConditionalOnMissingBean(type =
JwtDecoder)`), proven by `NoGeneratedPasswordStartupTest`.

### Entry point

`GenericUnauthorizedEntryPoint` answers every failure with the same 401 and
body `{"error":"unauthorized"}`, whatever the cause. It is set on the filter
(invalid token) and, for a missing token, through an explicit
`DelegatingAuthenticationEntryPoint`: 401 on protected paths,
`Http403ForbiddenEntryPoint` elsewhere. A single
`defaultAuthenticationEntryPointFor` would not do: with one mapping and no
default, the builder returns that entry point for every request (`OBSERVE`).

### Login

- `POST /api/auth/login` is public but not exempt from CSRF: a foreign page
  must not be able to log the browser in (login CSRF). It reads
  `{"username","password"}`, validated by hand in the `LoginRequest` record
  (no validation starter), whose `toString` masks the password.
- Success: 204 and the auth cookie; the token never appears in a body, where
  a script could read it (`LoginEndpointTest#validLoginAnswersNoContentWithoutTokenInBody`).
- Every credential failure gets the same 401 `{"error":"invalid_credentials"}`:
  unknown user, wrong password, missing or empty field, password over 72 UTF-8
  bytes (BCrypt reads only 72 bytes, so longer passwords sharing a prefix
  would match). Same status, body and headers for an unknown user and a wrong
  password (`LoginEndpointTest#unknownUserAndWrongPasswordGetTheSameGenericAnswer`).
  The 72-byte boundary itself logs in
  (`LoginBoundaryTest#passwordOfExactly72Utf8BytesWithAMultiByteCharacterLogsIn`).
- A body that is not JSON, or not sent as JSON, gets 400
  `{"error":"invalid_request"}` from a handler local to `AuthController`, with
  no detail (`LoginValidationTest#unreadableRequestIsTheGenericInvalidRequest`).
  Without a CSRF token the answer is 403 even for an unreadable body: the CSRF
  filter runs before the body is read
  (`LoginCsrfTest#unreadableJsonWithoutCsrfIsForbiddenNotBadRequest`).
- `AdminAuthService` wraps a local `DaoAuthenticationProvider`; no
  `AuthenticationManager`, `AuthenticationProvider` or `UserDetailsService`
  bean is published. Only `BadCredentialsException`, which the provider also
  raises for an unknown user, becomes a failed login; any other exception
  propagates instead of being hidden as a refusal.
- The username is compared with `MessageDigest.isEqual`.
- Timing: the provider calls `matches` once in both cases, against the
  configured hash for a wrong password and against a dummy hash for an
  unknown user. The `PasswordEncoder` bean is built with the cost read from
  the configured hash, so the dummy hash has the same cost. Proven by a spy
  encoder, with costs 12 and 13 so that the cost is derived and not a
  constant: `LoginTimingTest#wrongPasswordCallsMatchesOnceAgainstTheConfiguredHash`,
  `LoginTimingTest#unknownUserCallsMatchesOnceAgainstADummyHashOfTheConfiguredCost`.
  Publishing the `PasswordEncoder` bean does not bring back Boot's default
  user (`NoGeneratedPasswordStartupTest` stays green).
- `AdminTokenIssuer` signs with a local `NimbusJwtEncoder`, HS256, the
  injected `Clock` and the configured TTL. The token carries exactly `iss`,
  `sub`, `iat` and `exp`, which is where the `iat` guarantee of the
  verification section now lives
  (`LoginEndpointTest#issuedTokenIsHs256SignedWithTheApplicationSecretAndCarriesIatExpSubIss`).

### Auth cookie

`__Host-portfolio_auth`: HttpOnly, Secure, SameSite=Strict, Path=/, no Domain,
Max-Age equal to the token TTL (30 minutes by default, 5 to 120). Secure is
forced, not copied from the request: behind a proxy terminating TLS the
request looks plain HTTP. The `__Host-` prefix makes the browser require
Secure, Path=/ and no Domain, so a sibling site cannot plant the cookie.
Checked on the raw `Set-Cookie` header of a real server, since
`MockHttpServletResponse` does not render SameSite
(`LoginEndpointTest#validLoginSetsOneAuthCookieWithEveryAttribute`).

### CSRF

- Double-submit cookie: the standard `CookieCsrfTokenRepository`
  (`withHttpOnlyFalse`), cookie `__Host-XSRF-TOKEN` (Secure, SameSite=Strict,
  Path=/, no Domain, readable by the frontend), header `X-XSRF-TOKEN`. The
  cookie customizer runs after the repository's own settings (`OBSERVE`), so
  no custom repository class is needed. The frontend fetches the cookie from
  `GET /api/auth/csrf` (204) and echoes it in the header.
- The CSRF cookie is a session cookie, without Max-Age: it is not an
  authentication secret, and the frontend fetches a new one after each
  rotation.
- Not `csrf.spa()`. Its `SpaCsrfTokenRequestHandler` sets the XOR handler's
  request attribute name to null, and `CsrfTokenRequestAttributeHandler`
  then loads the token on every request to read its parameter name
  (`OBSERVE`, bytecode 7.1.1): every response set the cookie, and
  `StatelessSessionTest` and `CsrfCookieScopeTest` were red with `spa()`. The
  plain `CsrfTokenRequestAttributeHandler` loads the token only when read and
  accepts the raw header value that axios sends. It drops the XOR masking,
  which only protects a token rendered in a response body against BREACH.
  Rule: the CSRF token never appears in a response body.
- Among safe requests, only `GET /api/auth/csrf` sets the cookie
  (`CsrfCookieScopeTest#responseSetsNoCsrfCookie`).
- Characterized and accepted: a POST refused for a missing CSRF token gets a
  403 that also sets a fresh `__Host-XSRF-TOKEN`, with the same attributes.
  `CsrfFilter` calls `DeferredCsrfToken.get()`, which generates and saves a
  token when none was sent (`OBSERVE`). It reveals nothing
  (`CsrfCookieScopeTest#postWithoutCsrfIsForbiddenWithAFreshCsrfCookieAndBootErrorBody`).
- The repository is a bean, so that the controller can rotate the token, and
  is still passed to `csrf()` explicitly. No bean of that type is adopted by
  Spring Security or Boot (`OBSERVE`: the only bean lookup of `CsrfConfigurer`
  is the `ObservationRegistry`, and no Boot 4.1.1 jar references the type).
- Rotation by `saveToken(null)` after a successful login and after a logout,
  never after a failed login: a 401 changes nothing, so the frontend can retry
  with its token (`CsrfRotationTest#successfulLoginClearsTheCsrfCookieWithItsIssuedAttributes`,
  `CsrfRotationTest#logoutClearsTheCsrfCookieWithItsIssuedAttributes`,
  `CsrfRotationTest#failedLoginDoesNotTouchTheCsrfCookie`). After the login,
  the old token sent in the header is refused
  (`CsrfRotationTest#oldTokenInHeaderWithTheNewCookieIsForbidden`,
  `CsrfRotationTest#oldTokenInHeaderWithoutCookieAfterLoginIsForbidden`), and
  the logout works with the new token
  (`CsrfRotationTest#afterLoginTheFrontendFetchesANewTokenAndLogsOutWithIt`).

### Logout

- `POST /api/auth/logout` is public and CSRF protected, `POST` only
  (`LogoutEndpointTest#getLogoutIsDeniedByDefault`). It answers 204, clears
  the auth cookie and rotates the CSRF token.
- It reads no token, so it is idempotent and an expired, forged or unreadable
  cookie cannot block it (`LogoutEndpointTest#logoutWithoutAuthCookieStillAnswersNoContentAndClearsTheCookie`,
  `LogoutEndpointTest#logoutWithUnusableAuthCookieAnswersNoContentAndClearsIt`).
  Without a valid CSRF token it is refused and the cookie is left alone, so a
  foreign page cannot log the admin out
  (`LogoutEndpointTest#logoutWithoutCsrfCookieOrHeaderIsForbidden` and the
  three other CSRF cases).
- The clearing cookie comes from the same builder as the issued one
  (`AuthCookies#clearedAuthCookie`): the browser deletes a cookie only when
  name, Path and Domain match, and ignores a `__Host-` cookie without Secure.
  The test compares it with the cookie of a real login, plus absolute checks
  (`LogoutEndpointTest#logoutClearsTheAuthCookieWithTheAttributesOfTheIssuedCookie`).

### Clearing cookies: Max-Age=0 or a past Expires

The two cookies are cleared by different writers, and the raw headers differ
(`OBSERVE`, real server):

- auth cookie, written by `ResponseCookie` as a raw header:
  `__Host-portfolio_auth=; Path=/; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure; HttpOnly; SameSite=Strict`.
  R17 requires `Max-Age=0`;
- CSRF cookie, written by the standard repository through the container
  (`addCookie`): `__Host-XSRF-TOKEN=; Expires=Thu, 01 Jan 1970 00:00:10 GMT; Path=/; Secure; SameSite=Strict`,
  without Max-Age. R18 therefore requires an empty value, an Expires in the
  past and no positive Max-Age. Browsers delete the cookie in both cases.

### Cookies on the servlet response, not on the ResponseEntity

Spring MVC copies each header of a returned `ResponseEntity` onto the response
with `put`, except `Vary` (`OBSERVE`, `HttpEntityMethodProcessor`,
spring-webmvc 7.0.9). A `Set-Cookie` set on the `ResponseEntity` therefore
replaced the clearing CSRF cookie that `saveToken(null)` had just added: the
first green run of the logout left the rotation tests red with no CSRF cookie
at all. The auth cookies are added with `response.addHeader`, next to the
repository's cookie.

### Spring Security defaults

`HttpSecurityConfiguration.httpSecurity()` applies, in 7.1.1: `csrf`,
`WebAsyncManagerIntegrationFilter`, `exceptionHandling`, `headers`,
`sessionManagement`, `securityContext`, `requestCache`, `anonymous`,
`servletApi`, `DefaultLoginPageConfigurer`, `logout`, then CORS if a
`UrlBasedCorsConfigurationSource` bean exists, the `AbstractHttpConfigurer`
entries of `spring.factories` and the `Customizer<HttpSecurity>` beans
(`OBSERVE`, bytecode, and the filter list logged at startup).

| Default | State here |
| --- | --- |
| `csrf` | replaced (cookie repository, plain handler), covered by `CsrfCookieTest`, `CsrfCookieScopeTest`, `LoginCsrfTest` |
| `exceptionHandling` | replaced (401 on protected paths, 403 elsewhere), covered by `AuthMeSecurityTest`, `AdminPathSecurityTest` |
| `headers` | CSP, Referrer-Policy, frame options and nosniff covered by `SecurityHeadersTest` and `AuthSecurityHeadersTest`; Cache-Control and HSTS left as defaults, not tested |
| `sessionManagement`, `securityContext` | stateless, covered by `StatelessSessionTest` and `LoginStatelessSessionTest` |
| `anonymous` | active; it makes denied public routes answer 403, covered indirectly by the 403 tests |
| `cors` | configured explicitly, no bean, covered by `CorsConfigTest` and `AuthCorsConfigTest` |
| `DefaultLoginPageConfigurer` | adds no filter, as there is no form login |
| `spring.factories` configurers, `Customizer<HttpSecurity>` beans | none |
| `logout` | disabled, see below |
| `WebAsyncManagerIntegrationFilter`, `servletApi`, `requestCache` | active, no test; judged inert: no asynchronous request, no call to `request.login()` or `request.logout()`, and `NullRequestCache` under the stateless policy (`DEDUIT`, bytecode) |

The default `logout` put a `LogoutFilter` on `POST /logout` ahead of
authorization: a route outside the default denial, and a second logout next
to ours. With a valid CSRF token it answered 302 to `/login?logout`, cleared
the CSRF cookie and left the auth cookie (`OBSERVE`). It is disabled, and
`POST /logout` is now denied like any unknown route
(`DefaultLogoutDisabledTest#defaultLogoutWithValidCsrfIsDeniedLikeAnUnknownRoute`).

### Error bodies of the 403

The slice plan stated that a CSRF 403 has an empty body. That holds only
under MockMvc, which performs no error dispatch. On a real server every 403
(CSRF refusal, or default denial with a valid token) has the body of Boot's
`/error`, exactly `timestamp`, `status` (403), `error` (`Forbidden`) and
`path`, frozen by
`CsrfCookieScopeTest#postWithoutCsrfIsForbiddenWithAFreshCsrfCookieAndBootErrorBody`
and `DefaultLogoutDisabledTest#defaultLogoutWithValidCsrfIsDeniedLikeAnUnknownRoute`.

### CORS, headers, session and logs of the auth routes

- CORS is unchanged: `GET` only, `allowCredentials(false)`. A listed origin
  cannot send a cross-origin POST to login or logout, and no response allows
  credentials (`AuthCorsConfigTest#preflightPostFromListedOriginIsRejectedWithoutCredentials`,
  `AuthCorsConfigTest#getCsrfFromListedOriginNeverAllowsCredentials`).
- Every 204, 400, 401 and 403 of csrf, login, logout and me carries the API
  security headers (`AuthSecurityHeadersTest#authResponseCarriesTheSecurityHeaders`)
  and sets no cookie other than the two `__Host-` cookies, `JSESSIONID`
  included (`LoginStatelessSessionTest#authResponseSetsNoSessionCookie`).
- With Spring Security and the application at DEBUG, the whole flow, failures
  included, logs no password, JWT or cookie value
  (`AuthLoggingTest#authFlowLogsNoPasswordJwtOrCookieValue`).

### Questions settled in group C

- Q1: the failure code stays `invalid_credentials`.
- Q2: a missing, empty or over-72-byte field is the generic 401; an
  unreadable body or a wrong Content-Type is the generic 400; without CSRF,
  403 first.
- Q3: the dummy BCrypt hash has the configured cost, proven by a spy in a
  `@SpringBootTest` (the `PasswordEncoder` bean is published).
- Q4: issuance lives in its own class, `AdminTokenIssuer`.
- Q5: the login and logout complement of R27 and the CORS check of the auth
  routes are new classes, `LoginStatelessSessionTest` and `AuthCorsConfigTest`.
- Q6: the `__Host-` cookies are checked by hand in a browser (see open points).
- Q7: the username is compared with `MessageDigest.isEqual` (see limits).
- Logout Q1: the stateless double-submit limit is characterized, not fixed
  (see limits).
- Logout Q2: no rotation after a failed login.
- Logout Q3: the CSRF repository is a bean, passed explicitly to `csrf()`.
- Logout Q4: the token still valid after a logout is characterized (see
  limits).

## Deviations from the RFCs

- No `WWW-Authenticate` header on the 401, although RFC 9110 requires one.
  The cookie is not an HTTP authentication scheme, and announcing `Bearer`
  would invite clients to use a header this API ignores. Spring's own entry
  point would also have leaked the reason in `error_description` (for example
  "Jwt expired at ...").
- A token whose `exp` equals now is accepted, although RFC 7519 requires
  rejecting it "on or after" `exp`: `JwtTimestampValidator` rejects only when
  now is strictly after `exp`. The window is one instant; no custom validator.
  Characterized by `tokenExpiringExactlyNowIsAcceptedBySpringTimestampValidator`.
- `iat` is not required at verification. Spring's `MappedJwtClaimSetConverter`
  derives a missing `iat` from `exp - 1 s` before any validator runs
  (`OBSERVE`), so a validator can never see it absent. Requiring it would add
  no security: only the holder of the secret can sign, and it could add an
  `iat` anyway. The guarantee moves to issuance: group C tests that the issued
  token carries `iat`, `exp`, `sub` and `iss`. Characterized by
  `tokenWithoutIssuedAtIsAcceptedBecauseSpringDerivesIt`.

## Limits

- `LIMITE`: `AdminProbeNotScannedTest` only proves its point together with a
  mutation (moving the probe under `io.github.corentinferry`), planned for
  group E.
- `LIMITE`: `NoGeneratedPasswordStartupTest` has no positive witness of the
  password line itself: the application cannot start without the `JwtDecoder`
  bean, which the filter chain needs.
- `LIMITE` (timing, Q7): the equal BCrypt work of an unknown user and of a
  wrong password is proven by counting `matches` calls and checking the
  dummy hash cost, not by measuring durations. `MessageDigest.isEqual` is
  constant-time on equal lengths only, so the length of the admin username can
  still show through the timing.
- `LIMITE` (stateless double-submit): the server keeps no CSRF state and only
  compares the cookie with the header. After a rotation, a client that
  ignores the clearing cookie and sends the old cookie with the old header is
  still accepted (`CsrfRotationTest#oldCookieAndOldHeaderAreStillAcceptedAfterRotation`).
  The rotation relies on the browser applying the deletion. A foreign site
  cannot exploit it, since it cannot read the cookie to copy it into the
  header.
- `LIMITE`: no renewal and no revocation list. A token stays valid until its
  `exp` after a logout: replayed by hand, the old cookie still authenticates
  `GET /api/auth/me` (`LogoutEndpointTest#replayedAuthCookieStillAuthenticatesMeAfterLogout`).
  Global revocation means changing `PORTFOLIO_AUTH_JWT_SECRET` and restarting.
- `LIMITE`: never run `org.springframework.web` at DEBUG or TRACE in
  production. Jackson quotes the content of an unreadable body in its error
  message (for example `Unrecognized token '...'`), and Spring MVC logs that
  message at DEBUG, so a password typed into a malformed body would reach
  the logs. A readable login is still logged through the masked `toString`.
  Characterized by `WebDebugLoggingLimitTest#webDebugQuotesAnUnreadableBodyButNeverTheMaskedPassword`
  and guarded by `WebLoggingLevelGuardTest#productionConfigurationKeepsSpringMvcBelowDebug`,
  which starts the application with its production configuration. Parsing
  the body by hand was rejected: framework DEBUG logs are not safe in
  general, and hiding one message would give a false sense of safety.
- `LIMITE`: the test of the issued claims freezes exactly `iat`, `exp`, `sub`
  and `iss`; adding a claim such as `jti` breaks it on purpose.
- `LIMITE`: several negative tests were green before the code they protect
  existed. An earlier rule already refused the request for the CSRF refusals
  of `LoginCsrfTest` and `LogoutEndpointTest`,
  `LogoutEndpointTest#getLogoutIsDeniedByDefault` and
  `CsrfRotationTest#oldTokenInHeaderWithTheNewCookieIsForbidden`; no rotation
  existed yet for `CsrfRotationTest#failedLoginDoesNotTouchTheCsrfCookie`.
  `LoginTimingTest` was first red on a missing bean, never on its assertions.
  Their proof comes from the mutations of group E.

## Open points

- `POINT OUVERT`: revocation of tokens before `exp`, to decide later.
- `POINT OUVERT`: rate limiting of login attempts, deferred to slice 9b, which
  is mandatory before any deployment.
- `POINT OUVERT`: give every 403 the same generic JSON body instead of
  Boot's `/error` body, in slice 10 or 13.
- `POINT OUVERT`: the browser check of the `__Host-` cookies (Q6), done by
  hand by the admin, is not recorded yet.

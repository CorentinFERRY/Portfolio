# 0012 - Admin authentication

Date: 2026-11-29
Status: Accepted (slice 9)

## Context

Slice 9 lets the single admin sign in. The backend verifies the JWT that the
browser sends back in the `__Host-portfolio_auth` cookie, issues that cookie
(login), protects state-changing requests with a CSRF cookie, adds the logout
and rotates the CSRF token. The frontend side adds the
document CSP, a guard on the dev proxy, the auth service and the login form
(note k).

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
authentication manager that the login uses. The `JwtDecoder` is a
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

- Amended in slice 10b: the auth routes are out of CORS. Slice 9 had left
  them under the rule of `/api/**`, so a listed origin could read
  `GET /api/auth/csrf` and got `Access-Control-Allow-Origin` on
  `GET /api/auth/me`. An empty configuration on `/api/auth/**` now refuses
  every cross-origin request there with a 403, even from a listed origin, and
  `/api/auth/csrf` is no longer readable from another origin
  (`AuthCorsConfigTest#getCsrfFromListedOriginIsRejectedWithoutCookie`,
  `AuthCorsConfigTest#preflightPostFromListedOriginIsRejectedWithoutCredentials`,
  `AuthRoutesCorsTest#meFromListedOriginHasNoAllowOrigin`). The change is
  deliberate: 2 tests that expected the former behaviour of `/api/auth/csrf`
  were rewritten (`docs/slice10b-requirements.md`).
- The frontend is not affected: it calls `/api/auth` with a relative URL,
  through the Vite proxy in dev and preview, so its requests are same-origin
  and not CORS (`AuthRoutesCorsTest#sameOriginAuthFlowIsServed`,
  `vite-proxy.spec.ts`).
- The rest of the API keeps `GET` only and `allowCredentials(false)`: no
  response allows credentials
  (`AuthCorsConfigTest#preflightGetProjectsFromListedOriginIsAllowedWithoutCredentials`).
- Every 204, 400, 401 and 403 of csrf, login, logout and me carries the API
  security headers (`AuthSecurityHeadersTest#authResponseCarriesTheSecurityHeaders`)
  and sets no cookie other than the two `__Host-` cookies, `JSESSIONID`
  included (`LoginStatelessSessionTest#authResponseSetsNoSessionCookie`).
- With Spring Security and the application at DEBUG, the whole flow, failures
  included, logs no password, JWT or cookie value
  (`AuthLoggingTest#authFlowLogsNoPasswordJwtOrCookieValue`).

### Browser check (Q6)

`MANUAL`: checked by hand on 29/11/2026 in Chrome 158 and Firefox 161,
through the Vite proxy on `http://localhost:5173`, with the backend started
by the admin with their own environment file. Steps 1 to 6 conform in both
browsers:

1. `GET /api/auth/csrf` answers 204 with a readable CSRF cookie;
2. the login answers 204; the HttpOnly auth cookie is absent from
   `document.cookie`, and the CSRF cookie is cleared;
3. `GET /api/auth/me` answers 200;
4. a new CSRF token, different from the first, is fetched;
5. the logout answers 204 and clears both cookies;
6. `GET /api/auth/me` answers 401.

Cookie attributes, read in the developer tools of both browsers, conform:
`__Host-` prefix accepted, Secure, SameSite Strict, Path `/`, no Domain. No
cookie is rejected.

### Questions settled for the login, CSRF and logout

- Q1: the failure code stays `invalid_credentials`.
- Q2: a missing, empty or over-72-byte field is the generic 401; an
  unreadable body or a wrong Content-Type is the generic 400; without CSRF,
  403 first.
- Q3: the dummy BCrypt hash has the configured cost, proven by a spy in a
  `@SpringBootTest` (the `PasswordEncoder` bean is published).
- Q4: issuance lives in its own class, `AdminTokenIssuer`.
- Q5: the login and logout complement of R27 and the CORS check of the auth
  routes are new classes, `LoginStatelessSessionTest` and `AuthCorsConfigTest`.
- Q6: the `__Host-` cookies are checked by hand in a browser (see "Browser
  check (Q6)").
- Q7: the username is compared with `MessageDigest.isEqual` (see limits).
- Logout Q1: the stateless double-submit limit is characterized, not fixed
  (see limits).
- Logout Q2: no rotation after a failed login.
- Logout Q3: the CSRF repository is a bean, passed explicitly to `csrf()`.
- Logout Q4: the token still valid after a logout is characterized (see
  limits).

### Frontend (note k)

Tests are cited as file and test name.

Document CSP:

- `base-uri` and `form-action` are `'none'` in the document CSP, dev and
  preview, which closes the open point of ADR 0010. The exact policy string
  is checked (`vite-security-headers.spec.ts`, "serves the production
  document csp from vite preview" and "serves the dev document csp from vite
  dev server"). The login form has no `action` attribute and is submitted by
  script, so `form-action 'none'` blocks nothing (`LoginForm.spec.ts`, "has
  no action attribute, so form-action none blocks nothing" and "prevents the
  native submission").

Dev proxy guard (`vite-proxy.spec.ts`), on the resolved dev and preview
configurations:

- No `changeOrigin` ("never enables changeOrigin"). The risk is described in
  the proxy section of ADR 0010: with the backend's `Host`, the login and
  logout POSTs would become cross-origin and be refused (`DEDUIT`: from the
  Vite source, which rewrites `Host` when `changeOrigin` is set, and from the
  CORS configuration, `GET` only; never run with `changeOrigin` enabled.
  `AuthCorsConfigTest` only covers preflights and a `GET`, sent directly to
  the backend).
- No string shorthand ("never uses the string shorthand, which Vite expands
  with changeOrigin: true"): Vite turns `'/api': '<target>'` into an entry
  with `changeOrigin: true` (`OBSERVE`, `proxyMiddleware` in the Vite 8.4
  source).
- No `cookieDomainRewrite` and no `cookiePathRewrite` ("never rewrites the
  domain or the path of cookies"): a Domain, or a Path other than `/`, makes
  the browser reject a `__Host-` cookie.
- `/api` is proxied by both servers ("proxies /api from both servers"), so
  the other checks never pass on an empty proxy.

Auth service (`services/auth.ts`, tested by `auth.spec.ts` with the real
axios and a fake `XMLHttpRequest`, because axios adds the CSRF header inside
its xhr adapter):

- A dedicated axios instance, so the CSRF settings do not apply to every axios
  call. Amended in slice 11: they are exported as `CSRF_SETTINGS`, and the
  admin repository service uses them too, see
  `0016-admin-repository-service.md`. `xsrfCookieName` is
  `__Host-XSRF-TOKEN`, since axios reads `XSRF-TOKEN` by default ("sends
  X-XSRF-TOKEN from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN"). axios
  sends the header on same-origin requests only.
- `xsrfHeaderName` is set to `X-XSRF-TOKEN`, the axios default (`OBSERVE`,
  axios 1.21.1). Removing it is an equivalent mutation, not run; the setting
  stays explicit as the contract with the backend.
- `login` and `logout` fetch a CSRF token first, then post, then fetch a new
  token after a success, because the backend clears it ("fetches a csrf
  token, posts the credentials as json, then fetches a new token", "leaves a
  fresh csrf cookie after the backend cleared it on login", and the same two
  tests for the logout). No new token after a 401, which leaves the token
  valid ("rejects a 401 invalid_credentials with InvalidCredentialsError and
  keeps the token"). If the fetch that follows a success fails, the action
  still resolves: the admin is signed in or out, and the next action fetches
  a token first ("resolves when the login succeeds but the next csrf fetch
  fails", "resolves when the logout succeeds but the next csrf fetch fails").
- Three typed errors: `InvalidCredentialsError` for any 401 on login,
  `TooManyAttemptsError` for a 429 on login (added in slice 11, see ADR
  0013), `AuthUnavailableError` for everything else (400, 403, 5xx, network,
  timeout, invalid body). They keep no response, no axios error and no
  `cause`; a sentinel in the server body appears neither in the message, nor
  in `JSON.stringify`, nor in the cause ("keeps no server detail and no
  credential in InvalidCredentialsError", the same test for
  TooManyAttemptsError, and the "rejects with the generic error on ..." cases
  of each function).
- `me` returns `{ username }` only, or `null` on a 401 ("returns only the
  username of the signed-in admin", "returns null when signed out (401)").
- No `localStorage` or `sessionStorage` ("never touches localStorage or
  sessionStorage during the whole flow").

Login form (`components/LoginForm.vue`, tested by `LoginForm.spec.ts`, which
mocks the service and only knows its typed errors):

- The component keeps an error code, not a text, and renders one of three
  fixed messages by interpolation: "Identifiants incorrects" for
  `InvalidCredentialsError`, "Trop de tentatives de connexion, réessayez plus
  tard" for `TooManyAttemptsError` (added in slice 11), "Une erreur est
  survenue, réessayez" for any other error. The message never names a field,
  and no server or error text is rendered ("shows the single generic message
  on InvalidCredentialsError", "never names the username or the password in
  the message", "shows the dedicated message on TooManyAttemptsError", "shows
  the distinct generic message on AuthUnavailableError", "shows the distinct
  generic message, never the error text, on an unexpected error"). Three end
  to end tests run the real service: a sentinel in a 401 and a 500 ("never
  renders the server text of a 401 or a 500"), a sentinel in a 429 ("shows
  the blocked message, never the server text, on a 429"), and a silent
  backend ("enables the button again when the backend never answers").
- The message is in a `role="alert"` element, present only after an error
  ("shows the message in a role alert element only after an error").
- The password field is `type="password"`; the fields declare
  `autocomplete` `username` and `current-password` and have labels linked by
  `for` and `id` ("masks the password and declares it as the current
  password", "declares the username field for password managers", "links a
  label to the username field by for and id", "links a label to the password
  field by for and id").
- The button is disabled while the request is pending, a second submit does
  not call `login` again, and the button is enabled again after an error,
  since `pending` is reset in a `finally` ("disables the button while the
  request is pending and enables it after", "does not call login a second
  time when submitted again while pending", "enables the button again after
  InvalidCredentialsError", "enables the button again after
  AuthUnavailableError").

Timeouts (added in slice 11, requirements in `docs/slice11-requirements.md`):

- 10 s for each auth request, 20 s for `GET /api/projects`. A timeout gives
  the generic error of the service, without a new type ("gives up on a silent
  login at 10 s, not before" and its csrf, logout and me cases;
  `projects-timeout.spec.ts`, "gives up on a silent backend at 20 s, not
  before").
- The backend waits for GitHub up to `GITHUB_LOAD_TIMEOUT_MS`, 15 s by
  default, before its 503. The 20 s leave a margin of 5 s; a shorter browser
  limit would hide the 503. The two values are not linked: raising
  `GITHUB_LOAD_TIMEOUT_MS` to about 20 s or more requires raising
  `PROJECTS_TIMEOUT_MS` in `services/projects.ts` too, and `ADMIN_TIMEOUT_MS`
  in `services/adminRepositories.ts` (ADR 0016).
- The limit applies to each request. A login sends up to three of them (csrf,
  login, csrf), so it lasts 30 s at worst (`DEDUIT`).
- If the csrf fetch that follows a successful login never answers, the login
  still succeeds, once that fetch has timed out: the admin is already signed
  in ("resolves when the login succeeds but the next csrf fetch never
  answers").

Limits of the frontend:

- `LIMITE`: a login given up by the browser may still have been processed,
  and counted as an attempt, by the backend (`DEDUIT`).
- Closed in slice 11: `LoginForm.vue`, formerly not mounted anywhere, is shown
  at `/admin/login`, see `0015-frontend-router.md`.
- Closed in slice 11: the missing timeouts, see above.
- Closed in slice 11: the fake `XMLHttpRequest`, formerly duplicated in
  `auth.spec.ts` and `LoginForm.spec.ts`, is shared in `fakeXhr.ts`. It reads
  the handler when the request is sent, not when it answers, and its teardown
  fails if a request is still pending (`fakeXhr.spec.ts`).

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
  `iat` anyway. The guarantee moves to issuance: a login test checks that the issued
  token carries `iat`, `exp`, `sub` and `iss`. Characterized by
  `tokenWithoutIssuedAtIsAcceptedBecauseSpringDerivesIt`.

## Limits

- `LIMITE`: `AdminProbeNotScannedTest` only proves its point together with a
  mutation that moves the probe under `io.github.corentinferry` (ME10 in
  `docs/slice9-requirements.md`).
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
  The risk is not limited to DEBUG: without the local 400 handler of
  `AuthController`, `DefaultHandlerExceptionResolver` resolves the parser
  exception and logs it at WARN, so the unreadable body, password included,
  reaches the logs at the production level (`OBSERVE`, mutation ME24 in
  `docs/slice9-requirements.md`).
- `LIMITE`: the test of the issued claims freezes exactly `iat`, `exp`, `sub`
  and `iss`; adding a claim such as `jti` breaks it on purpose.
- `LIMITE`: several negative tests were green before the code they protect
  existed. An earlier rule already refused the request for the CSRF refusals
  of `LoginCsrfTest` and `LogoutEndpointTest`,
  `LogoutEndpointTest#getLogoutIsDeniedByDefault` and
  `CsrfRotationTest#oldTokenInHeaderWithTheNewCookieIsForbidden`; no rotation
  existed yet for `CsrfRotationTest#failedLoginDoesNotTouchTheCsrfCookie`.
  `LoginTimingTest` was first red on a missing bean, never on its assertions.
  Their proof comes from the mutations recorded in
  `docs/slice9-requirements.md`.

## Mutations

The mutations observed red, the equivalent and abandoned ones, and the test
counts are recorded in `docs/slice9-requirements.md`, not copied here.

## Open points

- `POINT OUVERT`: revocation of tokens before `exp`, to decide later.
- `POINT OUVERT`: login attempts are not rate limited yet. This is the
  subject of slice 9b, and it blocks any deployment.
- `POINT OUVERT`: the protection of R19 against an unreadable body is local
  to `AuthController`. A global protection is needed before the admin
  endpoints that receive a JSON body (slices 10 and 11d).
  Settled by `docs/decisions/0014-invalid-request-handling.md`.
- `POINT OUVERT`: give every 403 the same generic JSON body instead of
  Boot's `/error` body, in slice 10 or 13.

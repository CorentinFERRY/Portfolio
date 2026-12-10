# Slice 9 requirements traceability

Date: 2026-12-02
Slice: 9 (admin authentication: JWT cookie, CSRF, login, logout)

## Rule

Every row names at least one executable test, as `Classe#methode` for the
backend and as `file > describe > it` for the frontend, or the `MANUAL`
status. Test method counts come from grep of the `@Test` and
`@ParameterizedTest` annotations. Executed case counts come from the Maven
surefire reports and from the Vitest report, per file. No commit hash is
recorded here, and no tracked document refers to an untracked file. The
Mutation column lists only mutations that were observed red; when a
behaviour has no observed red mutation, the row says so. Mutations are
numbered M1 to M24 for the frontend and ME1 to ME38 for the backend; the
equivalent and abandoned ones are in "Limits". Decisions are in
`docs/decisions/0012-admin-authentication.md`.

## Counts

Backend, the 27 test classes added by slice 9:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Test methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `AuthCookieTokenResolverTest` | 8 | 0 | 8 | 8 |
| `AuthCorsConfigTest` | 2 | 1 | 3 | 4 |
| `AuthLoggingTest` | 1 | 0 | 1 | 1 |
| `AuthMeSecurityTest` | 25 | 0 | 25 | 25 |
| `AuthSecurityHeadersTest` | 0 | 1 | 1 | 9 |
| `CsrfCookieScopeTest` | 0 | 2 | 2 | 5 |
| `CsrfCookieTest` | 3 | 0 | 3 | 3 |
| `CsrfRotationTest` | 7 | 0 | 7 | 7 |
| `DefaultLogoutDisabledTest` | 2 | 0 | 2 | 2 |
| `LoginBoundaryTest` | 1 | 0 | 1 | 1 |
| `LoginCsrfTest` | 6 | 0 | 6 | 6 |
| `LoginEndpointTest` | 6 | 0 | 6 | 6 |
| `LoginStatelessSessionTest` | 1 | 1 | 2 | 10 |
| `LoginTimingTest` | 2 | 0 | 2 | 4 |
| `LoginValidationTest` | 0 | 2 | 2 | 14 |
| `LogoutEndpointTest` | 9 | 1 | 10 | 13 |
| `TestJwtsTest` | 1 | 0 | 1 | 1 |
| `WebDebugLoggingLimitTest` | 1 | 0 | 1 | 1 |
| `AdminAuthPropertiesSigningKeyTest` | 3 | 0 | 3 | 3 |
| `AdminAuthPropertiesStartupValidationTest` | 7 | 3 | 10 | 49 |
| `AdminAuthStartupOutputTest` | 2 | 1 | 3 | 7 |
| `AdminPathSecurityTest` | 7 | 0 | 7 | 7 |
| `AdminProbeNotScannedTest` | 1 | 0 | 1 | 1 |
| `NoGeneratedPasswordStartupTest` | 1 | 0 | 1 | 1 |
| `PublicEndpointsWithAuthCookieTest` | 1 | 3 | 4 | 17 |
| `StatelessSessionTest` | 0 | 1 | 1 | 7 |
| `WebLoggingLevelGuardTest` | 1 | 0 | 1 | 1 |
| Slice 9 total | 98 | 16 | 114 | 213 |

`LoginTimingTest` runs its two methods in two nested classes (cost 12 and
cost 13), hence 4 cases.

Whole backend suite: `Tests run: 496, Failures: 0, Errors: 0, Skipped: 0`
followed by `BUILD SUCCESS` (`./mvnw -o clean verify`). The slice 9 delta is
213 cases over the slice 8b baseline of 283 cases.

Frontend, files added or changed by slice 9 (Vitest):

| File | Executed tests (Vitest) |
| --- | --- |
| `vite-security-headers.spec.ts` | 5 (changed expectations, no test added) |
| `vite-proxy.spec.ts` | 4 |
| `auth.spec.ts` | 36 |
| `LoginForm.spec.ts` | 19 |

Whole frontend suite: `Test Files  9 passed (9)`, `Tests  101 passed (101)`.
The slice 9 delta is 59 tests over the slice 8 baseline of 42.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | Note |
| --- | --- | --- | --- | --- |
| R1 | Startup is refused when the username, hash or secret is missing or invalid (BCrypt cost outside 12 to 14, TTL outside 5 to 120), with a message that never holds the value | `AdminAuthPropertiesStartupValidationTest#invalidPropertyStopsStartup` (31 cases); `AdminAuthPropertiesStartupValidationTest#missingPropertiesStopStartup`; `AdminAuthPropertiesStartupValidationTest#failureMessagesNeverRepeatTheSecretValue`; `AdminAuthPropertiesStartupValidationTest#acceptedHashBinds`; `AdminAuthPropertiesStartupValidationTest#boundaryValuesBind` | ME35 (cases 26 and 27, and the first case of `failureMessagesNeverRepeatTheSecretValue`); ME36 (cases 24 and 25, root cause class) | ME35 and ME36 are the R28 mutations; these classes see them too. |
| R2 | The secret decodes to at least 32 bytes (31 refused, 32 accepted) | `AdminAuthPropertiesStartupValidationTest#invalidPropertyStopsStartup` (31-byte case); `AdminAuthPropertiesStartupValidationTest#boundaryValuesBind`; `AdminAuthPropertiesSigningKeyTest#signingKeyIsTheDecodedSecretForHmacSha256` | ME35 (31-byte case) | |
| R3 | `GET /api/auth/me` without a cookie is a generic 401 without `WWW-Authenticate` | `AuthMeSecurityTest#missingCookieIsGenericUnauthorized` | ME6b (3 cases of `AuthMeSecurityTest`) | ME6b: global `BearerTokenAuthenticationEntryPoint`. |
| R4 | A tampered cookie is a 401 | `AuthMeSecurityTest#tamperedPayloadIsGenericUnauthorized`; `TestJwtsTest#tamperedPayloadIsReadableWithTheForgedClaimsAndTheOriginalSignature` | ME6 | ME6: filter without entry point or failure handler, 17 cases of `AuthMeSecurityTest` with a token present. |
| R5 | A token signed with another key is a 401 | `AuthMeSecurityTest#tokenSignedWithAnotherKeyIsGenericUnauthorized` | ME6 | |
| R6 | An expired token is a 401 (injected clock); `exp` is required | `AuthMeSecurityTest#tokenExpiredOneSecondAgoIsGenericUnauthorized`; `AuthMeSecurityTest#tokenNotYetValidIsGenericUnauthorized`; `AuthMeSecurityTest#tokenWithoutExpiryIsGenericUnauthorized`; `AuthMeSecurityTest#tokenExpiringInOneSecondIsAccepted` | ME8 (60 s clock skew: expired and not yet valid); ME9 (empty `exp` allowed: token without expiry); ME6 | |
| R7 | `alg: none`, HS512 and RS256 are a 401 | `AuthMeSecurityTest#unsignedTokenIsGenericUnauthorized`; `AuthMeSecurityTest#hs512TokenSignedWithTheApplicationSecretIsGenericUnauthorized`; `AuthMeSecurityTest#rs256TokenIsGenericUnauthorized`; `AuthMeSecurityTest#hs256TokenWithEmptySignatureIsGenericUnauthorized` | ME6 | |
| R8 | An unreadable or empty cookie is a 401 | `AuthMeSecurityTest#emptyCookieIsGenericUnauthorized`; `AuthMeSecurityTest#cookieThatIsNotAJwtIsGenericUnauthorized`; `AuthMeSecurityTest#cookieWithTwoSegmentsIsGenericUnauthorized`; `AuthMeSecurityTest#cookieWithCharactersOutsideBase64UrlIsGenericUnauthorized`; `AuthMeSecurityTest#duplicateAuthCookieIsGenericUnauthorized` | ME6 | |
| R9 | A valid token gives 200 `{"username"}`; another or missing `sub` or `iss`, or a Bearer header alone, is a 401; a missing `iat` is accepted | `AuthMeSecurityTest#validCookieReturnsOnlyTheUsername`; `AuthMeSecurityTest#tokenForAnotherSubjectIsGenericUnauthorized`; `AuthMeSecurityTest#tokenWithoutSubjectIsGenericUnauthorized`; `AuthMeSecurityTest#tokenFromAnotherIssuerIsGenericUnauthorized`; `AuthMeSecurityTest#tokenWithoutIssuerIsGenericUnauthorized`; `AuthMeSecurityTest#validTokenInBearerHeaderWithoutCookieIsGenericUnauthorized`; `AuthMeSecurityTest#invalidBearerHeaderNextToValidCookieIsIgnored`; `AuthMeSecurityTest#tokenWithoutIssuedAtIsAcceptedBecauseSpringDerivesIt` | ME6 | The accepted missing `iat` is a characterization (ADR 0012). |
| R10 | An invalid cookie has no effect on `/api/projects` and `/api/health` | `PublicEndpointsWithAuthCookieTest#publicEndpointIgnoresAuthCookie`; `PublicEndpointsWithAuthCookieTest#publicEndpointIgnoresDuplicateAuthCookies`; `PublicEndpointsWithAuthCookieTest#publicEndpointIgnoresInvalidBearerHeader`; `PublicEndpointsWithAuthCookieTest#deniedRouteWithInvalidCookieStaysForbidden`; `AuthCookieTokenResolverTest#publicPathIgnoresTheCookie` | ME5 (global resolver: 2 cases of `AuthCookieTokenResolverTest`, 11 of `PublicEndpointsWithAuthCookieTest`) | |
| R11 | `GET /api/auth/csrf` answers 204 with a readable, Secure, Strict CSRF cookie on Path `/` | `CsrfCookieTest#csrfEndpointAnswersNoContent`; `CsrfCookieTest#csrfEndpointSetsExactlyOneCookieWithANonEmptyToken`; `CsrfCookieTest#csrfCookieIsReadableSecureStrictOnRootPathWithoutDomain`; `CsrfCookieScopeTest#responseSetsNoCsrfCookie` | ME11 (HttpOnly repository); ME12 (no `secure(true)`); ME13 (no `sameSite("Strict")`); ME15 (no `permitAll` on `GET /api/auth/csrf`) | |
| R12 | A login without CSRF or with an invalid CSRF token is a 403 without auth cookie | `LoginCsrfTest#loginWithoutCookieOrHeaderIsForbidden`; `LoginCsrfTest#loginWithCookieButNoHeaderIsForbidden`; `LoginCsrfTest#loginWithHeaderButNoCookieIsForbidden`; `LoginCsrfTest#loginWithHeaderDifferentFromCookieIsForbidden`; `LoginCsrfTest#unreadableJsonWithoutCsrfIsForbiddenNotBadRequest`; `LoginCsrfTest#loginWithTheTokenFromCsrfEndpointInCookieAndHeaderSucceeds` | ME22 (CSRF ignored on the login: the 5 negative cases); ME15 | The 5 negative cases were green before the login existed; ME22 is their proof. |
| R13 | A valid login answers 204 with an HttpOnly, Secure, Strict auth cookie on Path `/`, with Max-Age and no Domain, and no token in the body | `LoginEndpointTest#validLoginAnswersNoContentWithoutTokenInBody`; `LoginEndpointTest#validLoginSetsOneAuthCookieWithEveryAttribute`; `LoginEndpointTest#maxAgeAndExpFollowTheConfiguredTtl`; `LoginEndpointTest#issuedTokenIsHs256SignedWithTheApplicationSecretAndCarriesIatExpSubIss`; `LoginEndpointTest#cookieFromLoginAuthenticatesMe` | ME1 (no `httpOnly(true)`); ME2 (`secure(false)`); ME3 (no `sameSite("Strict")`) | |
| R14 | Unknown user and wrong password get the same status, body and headers | `LoginEndpointTest#unknownUserAndWrongPasswordGetTheSameGenericAnswer` | ME38 (`setHideUserNotFoundExceptions(false)` on the provider: an unknown user no longer gets the generic answer of a wrong password) | |
| R15 | One BCrypt `matches` in both cases | `LoginTimingTest#wrongPasswordCallsMatchesOnceAgainstTheConfiguredHash`; `LoginTimingTest#unknownUserCallsMatchesOnceAgainstADummyHashOfTheConfiguredCost` | ME33 (unknown user short-circuited before the provider: `Wanted but not invoked: passwordEncoder.matches`, costs 12 and 13) | |
| R16 | A malformed body, a missing field or a password over 72 bytes gets a generic answer without detail | `LoginValidationTest#readableButInvalidBodyIsTheGenericInvalidCredentials`; `LoginValidationTest#unreadableRequestIsTheGenericInvalidRequest`; `LoginBoundaryTest#passwordOfExactly72Utf8BytesWithAMultiByteCharacterLogsIn` | ME24 (local 400 handler removed: 5 unreadable cases); ME31 (`<=` replaced by `<`: the 72-byte boundary gives 401) | |
| R17 | A logout with CSRF answers 204 and clears the auth cookie (Max-Age=0, same attributes); without CSRF, 403 | `LogoutEndpointTest#logoutWithCsrfAnswersNoContentWithEmptyBody`; `LogoutEndpointTest#logoutClearsTheAuthCookieWithTheAttributesOfTheIssuedCookie`; `LogoutEndpointTest#logoutWithoutAuthCookieStillAnswersNoContentAndClearsTheCookie`; `LogoutEndpointTest#logoutWithUnusableAuthCookieAnswersNoContentAndClearsIt`; `LogoutEndpointTest#logoutWithoutCsrfCookieOrHeaderIsForbidden`; `LogoutEndpointTest#logoutWithCsrfCookieButNoHeaderIsForbidden`; `LogoutEndpointTest#logoutWithCsrfHeaderButNoCookieIsForbidden`; `LogoutEndpointTest#logoutWithCsrfHeaderDifferentFromCookieIsForbidden`; `LogoutEndpointTest#getLogoutIsDeniedByDefault` | ME1, ME2, ME3; ME4a (cleared cookie without Path); ME4b (cleared cookie with a Domain); ME4c (cleared cookie without Secure); ME20 (`permitAll` on every method: 405 instead of 403); ME21 (CSRF ignored on the logout) | |
| R18 | The CSRF token changes after login and logout | `CsrfRotationTest#successfulLoginClearsTheCsrfCookieWithItsIssuedAttributes`; `CsrfRotationTest#logoutClearsTheCsrfCookieWithItsIssuedAttributes`; `CsrfRotationTest#afterLoginTheFrontendFetchesANewTokenAndLogsOutWithIt`; `CsrfRotationTest#oldTokenInHeaderWithTheNewCookieIsForbidden`; `CsrfRotationTest#oldTokenInHeaderWithoutCookieAfterLoginIsForbidden`; `CsrfRotationTest#failedLoginDoesNotTouchTheCsrfCookie` | ME16 (no rotation after login); ME17 (no rotation on logout); ME18 (rotation on a failed login); ME19 (`Set-Cookie` on the `ResponseEntity`); ME11, ME12, ME13 | |
| R19 | No password, JWT or cookie value in the logs (Spring Security DEBUG included) or the errors | `AuthLoggingTest#authFlowLogsNoPasswordJwtOrCookieValue` | ME24 (local 400 handler removed: the unreadable body is logged at WARN); ME30 (`org.springframework.web` at DEBUG in `application.yml`) | Both replayed after the fix of the test, which searches a fixed witness marker in every log line. |
| R20 | Security headers on the 204, 401 and 403 of the auth routes | `AuthSecurityHeadersTest#authResponseCarriesTheSecurityHeaders` (9 cases) | ME25 (no `referrerPolicy(...)`) | |
| R21 | `/api/admin/**`: 401 without cookie; an authenticated unknown route is a generic 404 | `AdminPathSecurityTest#probeWithoutCookieIsGenericUnauthorized`; `AdminPathSecurityTest#probeWithInvalidCookieIsGenericUnauthorized`; `AdminPathSecurityTest#unknownAdminRouteWithoutCookieIsGenericUnauthorized`; `AdminPathSecurityTest#unknownAdminRouteWhenAuthenticatedIsNotFoundWithoutDetail`; `AdminPathSecurityTest#probeWithValidCookieIsServed`; `AdminPathSecurityTest#postWithValidCookieWithoutCsrfTokenIsForbidden`; `AdminPathSecurityTest#postWithValidCookieAndCsrfTokenIsServed`; `AdminProbeNotScannedTest#probeIsNotFoundWithoutExplicitImport` | ME6; ME6b; ME7 (`oauth2ResourceServer` DSL: the POST without CSRF passes); ME10 (probe moved under `io.github.corentinferry`) | |
| R22 | A preflight `POST /api/auth/login` from a listed origin is a 403 without `Allow-Credentials` | `AuthCorsConfigTest#preflightPostFromListedOriginIsRejectedWithoutCredentials`; `AuthCorsConfigTest#preflightGetCsrfFromListedOriginIsAllowedWithoutCredentials`; `AuthCorsConfigTest#getCsrfFromListedOriginNeverAllowsCredentials` | ME27 (`setAllowedMethods(GET, POST)`); ME28 (`setAllowCredentials(true)`) | Slice 10b renamed and reversed the 2 `/csrf` tests, which now expect a 403: `preflightGetCsrfFromListedOriginIsRejected` and `getCsrfFromListedOriginIsRejectedWithoutCookie` (`docs/slice10b-requirements.md`, R3). |
| R23 | Document CSP with `base-uri 'none'` and `form-action 'none'` | `vite-security-headers.spec.ts > vite document security headers > serves the production document csp from vite preview`; `vite-security-headers.spec.ts > vite document security headers > serves the dev document csp from vite dev server` | M1 (`base-uri 'self'`); M2 (`form-action 'self'`) | |
| R24 | Vite `/api` proxy without `changeOrigin` and without cookie rewrites | `vite-proxy.spec.ts > vite dev proxy > never enables changeOrigin`; `vite-proxy.spec.ts > vite dev proxy > never uses the string shorthand, which Vite expands with changeOrigin: true`; `vite-proxy.spec.ts > vite dev proxy > never rewrites the domain or the path of cookies`; `vite-proxy.spec.ts > vite dev proxy > proxies /api from both servers` | M3 (`changeOrigin: true`); M4 (string shorthand); M5 (`cookieDomainRewrite`); M6 (`cookiePathRewrite`); M7 (preview proxy with `changeOrigin: true`) | |
| R25 | Frontend service for csrf, login, logout and me; a 401 means signed out; no `localStorage` or `sessionStorage` | `auth.spec.ts > login > sends X-XSRF-TOKEN from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN`; `auth.spec.ts > login > fetches a csrf token, posts the credentials as json, then fetches a new token`; `auth.spec.ts > login > rejects a 401 invalid_credentials with InvalidCredentialsError and keeps the token`; `auth.spec.ts > login > keeps no server detail and no credential in InvalidCredentialsError`; `auth.spec.ts > login > resolves when the login succeeds but the next csrf fetch fails`; `auth.spec.ts > logout > fetches a csrf token, posts with X-XSRF-TOKEN, then fetches a new token`; `auth.spec.ts > me > returns null when signed out (401)`; `auth.spec.ts > me > rejects with the generic error on 500`; `auth.spec.ts > browser storage > never touches localStorage or sessionStorage during the whole flow` | M8 (no `xsrfCookieName`); M9 (axios error kept as `cause`); M10 (failure of the next csrf fetch propagated); M11 (no csrf fetch after login); M12 (no csrf fetch after logout); M13 (csrf fetch after a 401); M14 (`me` returns `null` on 5xx) | 36 tests in the file. |
| R26 | The dummy BCrypt hash of an unknown user has exactly the cost of the configured admin hash | `LoginTimingTest#unknownUserCallsMatchesOnceAgainstADummyHashOfTheConfiguredCost` (costs 12 and 13) | ME32 (encoder at cost 10: `expected: <12> but was: <10>`, and 13) | |
| R27 | No response sets `JSESSIONID` or another session cookie | `StatelessSessionTest#responseSetsNoCookie`; `LoginStatelessSessionTest#authResponseSetsNoSessionCookie`; `LoginStatelessSessionTest#validLoginSetsExactlyTheTwoSliceCookies` | ME26 (`HttpSessionCsrfTokenRepository`: `JSESSIONID`); ME6b (7 cases of `StatelessSessionTest`); ME16, ME19 | |
| R28 | A real startup refused for an invalid hash or secret never writes their value (stdout, stderr, logs, failure report), nor the message of the Base64 decoder | `AdminAuthStartupOutputTest#refusedStartupNeverWritesTheSecretValue`; `AdminAuthStartupOutputTest#refusedStartupForANonBase64SecretNeverWritesTheDecoderMessage`; `AdminAuthStartupOutputTest#captureSeesAValuePrintedByTheFailureReport` | ME35 (secret value in the error message); ME36 (Base64 cause chained: the decoder message reaches the failure report) | `captureSeesAValuePrintedByTheFailureReport` is the positive witness of the capture. |
| Q6 | The `__Host-` cookies are accepted by real browsers, with the expected attributes | none | none | `MANUAL`: checked on 29/11/2026 in Chrome 158 and Firefox 161 through the Vite proxy, steps 1 to 6 conform (ADR 0012, "Browser check (Q6)"). |
| — | The default Spring Security logout is disabled | `DefaultLogoutDisabledTest#defaultLogoutWithValidCsrfIsDeniedLikeAnUnknownRoute` | ME23 (default logout enabled again: 302) | |
| — | Web DEBUG limit, characterized and guarded | `WebDebugLoggingLimitTest#webDebugQuotesAnUnreadableBodyButNeverTheMaskedPassword`; `WebLoggingLevelGuardTest#productionConfigurationKeepsSpringMvcBelowDebug` | ME29 (`toString` of `LoginRequest` not masked); ME30 | |
| — | Login form with generic messages (not mounted before the router slice) | `LoginForm.spec.ts > LoginForm > shows the single generic message on InvalidCredentialsError`; `LoginForm.spec.ts > LoginForm > shows the distinct generic message on AuthUnavailableError`; `LoginForm.spec.ts > LoginForm > prevents the native submission`; `LoginForm.spec.ts > LoginForm > does not call login a second time when submitted again while pending`; `LoginForm.spec.ts > LoginForm > disables the button while the request is pending and enables it after`; `LoginForm.spec.ts > LoginForm > masks the password and declares it as the current password`; `LoginForm.spec.ts > LoginForm > declares the username field for password managers`; `LoginForm.spec.ts > LoginForm > enables the button again after InvalidCredentialsError`; `LoginForm.spec.ts > LoginForm > shows the message in a role alert element only after an error`; `LoginForm.spec.ts > LoginForm > links a label to the password field by for and id`; `LoginForm.spec.ts > LoginForm with the real auth service > never renders the server text of a 401 or a 500` | M15 (`error.message` rendered); M16 (`@submit` without `.prevent`); M17 (no pending guard); M18 (no `:disabled`); M19 (password as `type="text"`); M20 (`autocomplete="off"`); M21 (`AuthUnavailableError` shown as invalid credentials); M22 (`pending` reset on success only); M23 (no `role="alert"`); M24 (no `for` on the password label) | 19 tests in the file. |

## Limits

- ME14, removing `path("/")` from the CSRF cookie, is equivalent and not
  run: `CookieCsrfTokenRepository` uses `/` when the context path is empty,
  and no context path is configured. It stops being equivalent as soon as a
  `server.servlet.context-path` is added.
- ME34, comparing the username with `equals` instead of
  `MessageDigest.isEqual`, survives: no test measures durations (Q7). The
  functional answer is the same; only the timing differs.
- ME37, binding `jwt-secret` as a `byte[]`, is abandoned: it does not
  compile without changing a test, and a test is never changed to make a
  mutation compile.
- Removing `xsrfHeaderName` from the frontend service is equivalent and not
  run: `X-XSRF-TOKEN` is the axios default.
- `AuthLoggingTest` finds a whole JWT and a JWT quoted from its start
  (`eyJ`). An excerpt taken from the middle of a JWT would not be detected.
- `AdminAuthStartupOutputTest#refusedStartupForANonBase64SecretNeverWritesTheDecoderMessage`
  depends on the text of the JDK message (`Illegal base64 character`). If
  the JDK changes that text, the test stays green without proving anything.
- Login attempts are not rate limited. This is the subject of slice 9b, and
  it blocks any deployment.

# 0012 - Admin authentication

Date: 2026-11-29
Status: Accepted (group B of slice 9; groups C to E complete this note)

## Context

Slice 9 lets the single admin sign in. Group B verifies the JWT that the
browser sends back in the `__Host-portfolio_auth` cookie; issuing that cookie
(login), CSRF and logout come in group C.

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

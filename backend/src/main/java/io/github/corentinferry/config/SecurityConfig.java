package io.github.corentinferry.config;

import io.github.corentinferry.auth.AuthCookieTokenResolver;
import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.GenericUnauthorizedEntryPoint;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.DelegatingAuthenticationEntryPoint;
import org.springframework.security.web.authentication.Http403ForbiddenEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Denies every request by default so new routes stay private until they are
 * explicitly permitted here.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({CorsProperties.class, AdminAuthProperties.class, LoginLimitProperties.class})
public class SecurityConfig {

	/**
	 * The API only returns JSON, so a browser rendering any response must load
	 * nothing and must not frame it. This is a constant, not a property: a
	 * security policy is not environment configuration, and an environment
	 * variable must not be able to weaken it.
	 */
	private static final String API_CONTENT_SECURITY_POLICY =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, CorsProperties corsProperties, JwtDecoder jwtDecoder,
			CsrfTokenRepository csrfTokenRepository) throws Exception {
		// One matcher for both the cookie resolver and the authorization rule, so
		// the paths that read the cookie and the paths that require it cannot drift.
		RequestMatcher protectedPaths = new OrRequestMatcher(
				PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/auth/me"),
				PathPatternRequestMatcher.pathPattern("/api/admin/**"));
		AuthenticationEntryPoint unauthorized = new GenericUnauthorizedEntryPoint();
		return http
				// The source is passed directly, not published as a bean: Spring
				// Security would otherwise also apply a bean found by name or type,
				// and removing this line would not remove CORS.
				.cors(cors -> cors.configurationSource(corsConfigurationSource(corsProperties.allowedOrigins())))
				// Not spa(): its handler loads the token on every request, so every
				// response would set the cookie. The plain handler loads it only when
				// read, and accepts the raw token that axios sends in the header. It
				// drops the XOR masking, which only matters for a token rendered in a
				// response body: this token never is, it travels in a cookie only.
				.csrf(csrf -> csrf
						.csrfTokenRepository(csrfTokenRepository)
						.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// Spring Security enables logout by default: its filter answers
				// POST /logout before authorization, a route outside the default
				// denial, and is a second logout that clears the CSRF cookie but
				// not the auth cookie. Logging out is the controller's job.
				.logout(logout -> logout.disable())
				.headers(headers -> headers
						.contentSecurityPolicy(csp -> csp.policyDirectives(API_CONTENT_SECURITY_POLICY))
						.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
						.frameOptions(frame -> frame.deny())
						.contentTypeOptions(Customizer.withDefaults()))
				// Explicit default: a single defaultAuthenticationEntryPointFor would
				// become the entry point of every request, and denied public routes
				// would answer 401 instead of 403.
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(DelegatingAuthenticationEntryPoint.builder()
								.addEntryPointFor(unauthorized, protectedPaths)
								.defaultEntryPoint(new Http403ForbiddenEntryPoint())
								.build()))
				.addFilter(cookieJwtFilter(jwtDecoder, protectedPaths, unauthorized))
				.authorizeHttpRequests(authorize -> authorize
						// The container forwards a failed request to /error; denying that
						// forward would turn every 500 into an empty 403. A direct request
						// to /error is a normal dispatch and stays denied.
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.GET, "/api/health").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/projects").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/home").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
						// Public but not exempt from CSRF: a foreign page must not be
						// able to log the browser in (login CSRF).
						.requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
						// Public too, so that a browser holding an expired or forged
						// cookie can still log out; CSRF stops a foreign page from
						// logging the admin out.
						.requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()
						.requestMatchers(protectedPaths).authenticated()
						.anyRequest().denyAll())
				.build();
	}

	/**
	 * Wired by hand instead of the oauth2ResourceServer DSL, which exempts from
	 * CSRF every request carrying a token (harmless for a header, fatal for a
	 * cookie that the browser sends by itself) and cannot be told otherwise.
	 * The authentication manager is local, not a bean, so that Spring Security
	 * never adopts it as the global manager the login will rely on.
	 */
	private static BearerTokenAuthenticationFilter cookieJwtFilter(JwtDecoder jwtDecoder,
			RequestMatcher protectedPaths, AuthenticationEntryPoint unauthorized) {
		BearerTokenAuthenticationConverter converter = new BearerTokenAuthenticationConverter();
		converter.setBearerTokenResolver(new AuthCookieTokenResolver(protectedPaths));
		BearerTokenAuthenticationFilter filter = new BearerTokenAuthenticationFilter(
				new ProviderManager(new JwtAuthenticationProvider(jwtDecoder)), converter);
		filter.setAuthenticationEntryPoint(unauthorized);
		filter.setAuthenticationFailureHandler(new AuthenticationEntryPointFailureHandler(unauthorized));
		return filter;
	}

	/**
	 * The CSRF token lives in a cookie, not in a session, since the API is
	 * stateless. The customizer runs after the repository's own settings, so
	 * Secure is forced even behind a proxy terminating TLS, where
	 * request.isSecure() would be false. The __Host- prefix makes the browser
	 * require Secure, Path=/ and no Domain, so a sibling site cannot plant it.
	 * A bean so that the login and logout can rotate the token; it is still
	 * passed to csrf() explicitly, Spring Security adopts no such bean by itself.
	 */
	@Bean
	CsrfTokenRepository csrfTokenRepository() {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repository.setCookieName(AuthCookies.CSRF_COOKIE_NAME);
		repository.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Strict").path("/"));
		return repository;
	}

	private static CorsConfigurationSource corsConfigurationSource(List<String> allowedOrigins) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(allowedOrigins);
		configuration.setAllowedMethods(List.of(HttpMethod.GET.name()));
		// The authentication cookie is same-origin and never travels cross-origin:
		// credentials stay disallowed on purpose (AuthCorsConfigTest).
		configuration.setAllowCredentials(false);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		// The admin dashboard is served from the same origin, so no other site,
		// even a listed one, may read or call the admin routes. A configuration
		// without any origin rejects every cross-origin request with a 403; the
		// first registered pattern that matches wins, so it must come before
		// /api/**. A same-origin request is not CORS and is not affected.
		source.registerCorsConfiguration("/api/admin/**", new CorsConfiguration());
		// Same rule, same order constraint: the frontend calls the auth routes
		// from its own origin, so they have no legitimate cross-origin client.
		// The whole prefix, not each route, so that an auth route added later is
		// refused by default too.
		source.registerCorsConfiguration("/api/auth/**", new CorsConfiguration());
		// Registered even when the list is empty: an empty configuration rejects
		// every cross-origin request with an explicit 403, whereas a missing one
		// would let the request through without CORS headers.
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}

}

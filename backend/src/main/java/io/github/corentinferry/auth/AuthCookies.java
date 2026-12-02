package io.github.corentinferry.auth;

import org.springframework.http.ResponseCookie;

import java.time.Duration;

/**
 * Names and attributes of the authentication cookies. Constants, not properties: the
 * {@code __Host-} prefix makes the browser require Secure, Path=/ and no
 * Domain, and an environment variable must not be able to drop it.
 */
public final class AuthCookies {

	public static final String AUTH_COOKIE_NAME = "__Host-portfolio_auth";

	/** Readable by the frontend, which echoes it in the X-XSRF-TOKEN header. */
	public static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";

	private AuthCookies() {
	}

	/**
	 * The cookie that carries the admin JWT. HttpOnly keeps it out of reach of
	 * scripts; Secure is forced, not copied from the request, since a proxy
	 * terminating TLS makes the request look plain HTTP; SameSite=Strict keeps
	 * it off cross-site requests; Max-Age makes it die with the token.
	 */
	public static ResponseCookie authCookie(String token, Duration maxAge) {
		return authCookieBuilder(token).maxAge(maxAge).build();
	}

	/**
	 * Deletes the auth cookie: the browser drops it only if name, Path and
	 * Domain match the issued one, and ignores a __Host- cookie without Secure,
	 * so both cookies come from the same builder.
	 */
	public static ResponseCookie clearedAuthCookie() {
		return authCookieBuilder("").maxAge(Duration.ZERO).build();
	}

	private static ResponseCookie.ResponseCookieBuilder authCookieBuilder(String value) {
		return ResponseCookie.from(AUTH_COOKIE_NAME, value)
				.httpOnly(true)
				.secure(true)
				.sameSite("Strict")
				.path("/");
	}
}

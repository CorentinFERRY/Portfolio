package io.github.corentinferry.auth;

/**
 * Names of the authentication cookies. Constants, not properties: the
 * {@code __Host-} prefix makes the browser require Secure, Path=/ and no
 * Domain, and an environment variable must not be able to drop it.
 */
public final class AuthCookies {

	public static final String AUTH_COOKIE_NAME = "__Host-portfolio_auth";

	/** Readable by the frontend, which echoes it in the X-XSRF-TOKEN header. */
	public static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";

	private AuthCookies() {
	}
}

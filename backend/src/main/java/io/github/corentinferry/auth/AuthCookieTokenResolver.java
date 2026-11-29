package io.github.corentinferry.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;

/**
 * Reads the JWT from the auth cookie, and from nowhere else: the
 * Authorization header is never read.
 *
 * <p>The cookie is read on the protected paths only. A browser sends it to
 * every path, and a stale or broken cookie must never turn a public request
 * into a 401, which a token found there would do once rejected.
 */
public class AuthCookieTokenResolver implements BearerTokenResolver {

	private final RequestMatcher protectedPaths;

	public AuthCookieTokenResolver(RequestMatcher protectedPaths) {
		this.protectedPaths = protectedPaths;
	}

	@Override
	public String resolve(HttpServletRequest request) {
		if (!protectedPaths.matches(request) || request.getCookies() == null) {
			return null;
		}
		String token = null;
		boolean found = false;
		for (Cookie cookie : request.getCookies()) {
			if (AuthCookies.AUTH_COOKIE_NAME.equals(cookie.getName())) {
				// Two auth cookies are ambiguous (one may have been planted by a
				// sibling site), so neither is trusted.
				if (found) {
					throw new InvalidBearerTokenException("Invalid token");
				}
				found = true;
				token = cookie.getValue();
			}
		}
		return StringUtils.hasText(token) ? token : null;
	}
}

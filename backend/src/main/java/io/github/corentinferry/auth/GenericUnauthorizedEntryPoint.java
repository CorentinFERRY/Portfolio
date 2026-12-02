package io.github.corentinferry.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * Answers every authentication failure with the same 401, whatever the cause
 * (no cookie, expired, forged, wrong algorithm...): telling them apart would
 * help an attacker probe the token check.
 *
 * <p>No WWW-Authenticate header, unlike RFC 9110 asks: the cookie is not an
 * HTTP authentication scheme, and announcing Bearer would invite clients to
 * use a header this API ignores. Recorded in the slice 9 ADR.
 */
public class GenericUnauthorizedEntryPoint implements AuthenticationEntryPoint {

	private static final String BODY = "{\"error\":\"unauthorized\"}";

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write(BODY);
	}
}

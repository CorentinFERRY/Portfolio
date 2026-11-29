package io.github.corentinferry.controller;

import io.github.corentinferry.auth.MeResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints. GET /api/auth/me lets the frontend know whether
 * its cookie still holds a valid session.
 */
@RestController
public class AuthController {

	/**
	 * Gives the frontend a CSRF cookie before any login. The token is deferred
	 * and written only when read, so reading it here is what sets the cookie;
	 * no other response sets it.
	 */
	@GetMapping("/api/auth/csrf")
	public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
		csrfToken.getToken();
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/api/auth/me")
	public MeResponse me(Authentication authentication) {
		return new MeResponse(authentication.getName());
	}
}

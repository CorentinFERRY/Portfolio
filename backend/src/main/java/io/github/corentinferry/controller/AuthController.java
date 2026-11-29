package io.github.corentinferry.controller;

import io.github.corentinferry.auth.MeResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints. GET /api/auth/me lets the frontend know whether
 * its cookie still holds a valid session.
 */
@RestController
public class AuthController {

	@GetMapping("/api/auth/me")
	public MeResponse me(Authentication authentication) {
		return new MeResponse(authentication.getName());
	}
}

package io.github.corentinferry.controller;

import io.github.corentinferry.auth.AdminAuthService;
import io.github.corentinferry.auth.AdminTokenIssuer;
import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.LoginRequest;
import io.github.corentinferry.auth.MeResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints. GET /api/auth/me lets the frontend know whether
 * its cookie still holds a valid session.
 */
@RestController
public class AuthController {

	private static final ErrorBody INVALID_CREDENTIALS = new ErrorBody("invalid_credentials");
	private static final ErrorBody INVALID_REQUEST = new ErrorBody("invalid_request");

	private final AdminAuthService authService;
	private final AdminTokenIssuer tokenIssuer;

	public AuthController(AdminAuthService authService, AdminTokenIssuer tokenIssuer) {
		this.authService = authService;
		this.tokenIssuer = tokenIssuer;
	}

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

	/**
	 * Sets the auth cookie and answers 204: the token never appears in a body,
	 * where a script could read it. Every failure, unknown user, wrong password
	 * or malformed field, gets the same 401, so the answer tells nothing apart.
	 */
	@PostMapping("/api/auth/login")
	public ResponseEntity<ErrorBody> login(@RequestBody LoginRequest request) {
		return authService.authenticate(request)
				.map(username -> ResponseEntity.noContent()
						.header(HttpHeaders.SET_COOKIE,
								AuthCookies.authCookie(tokenIssuer.issue(username), tokenIssuer.ttl()).toString())
						.<ErrorBody>build())
				.orElseGet(() -> error(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS));
	}

	@GetMapping("/api/auth/me")
	public MeResponse me(Authentication authentication) {
		return new MeResponse(authentication.getName());
	}

	/**
	 * A body that is not a JSON object, or not sent as JSON. Local to this
	 * controller, and generic: Spring's default answer would go through /error
	 * and could describe what the parser rejected.
	 */
	@ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
	ResponseEntity<ErrorBody> invalidRequest() {
		return error(HttpStatus.BAD_REQUEST, INVALID_REQUEST);
	}

	private static ResponseEntity<ErrorBody> error(HttpStatus status, ErrorBody body) {
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
	}

	/** The only error shape of these endpoints: a code, never a detail. */
	record ErrorBody(String error) {
	}
}

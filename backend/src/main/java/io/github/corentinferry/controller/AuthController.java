package io.github.corentinferry.controller;

import io.github.corentinferry.auth.AdminAuthService;
import io.github.corentinferry.auth.AdminTokenIssuer;
import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.LoginOutcome;
import io.github.corentinferry.auth.LoginRequest;
import io.github.corentinferry.auth.MeResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints. GET /api/auth/me lets the frontend know whether
 * its cookie still holds a valid session; POST /api/auth/logout ends it in
 * the browser.
 */
@RestController
public class AuthController {

	private static final ErrorBody INVALID_CREDENTIALS = new ErrorBody("invalid_credentials");
	private static final ErrorBody INVALID_REQUEST = new ErrorBody("invalid_request");
	private static final ErrorBody TOO_MANY_ATTEMPTS = new ErrorBody("too_many_attempts");

	private final AdminAuthService authService;
	private final AdminTokenIssuer tokenIssuer;
	private final CsrfTokenRepository csrfTokenRepository;

	public AuthController(AdminAuthService authService, AdminTokenIssuer tokenIssuer,
			CsrfTokenRepository csrfTokenRepository) {
		this.authService = authService;
		this.tokenIssuer = tokenIssuer;
		this.csrfTokenRepository = csrfTokenRepository;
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
	 * A success rotates the CSRF token, since the authentication state changed;
	 * a failure changes nothing, so the frontend can retry with its token.
	 *
	 * <p>Once the attempt limit is reached, every attempt gets the same 429,
	 * right password included, with a fixed Retry-After: the window, not the
	 * time left, which would reveal the counter (ADR 0013). No cookie is touched.
	 */
	@PostMapping("/api/auth/login")
	public ResponseEntity<ErrorBody> login(@RequestBody LoginRequest login, HttpServletRequest request,
			HttpServletResponse response) {
		return switch (authService.authenticate(login)) {
			case LoginOutcome.Success success -> {
				rotateCsrfToken(request, response);
				addCookie(response, AuthCookies.authCookie(tokenIssuer.issue(success.username()), tokenIssuer.ttl()));
				yield ResponseEntity.noContent().build();
			}
			case LoginOutcome.InvalidCredentials invalid -> error(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS);
			case LoginOutcome.TooManyAttempts tooMany -> ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
					.header(HttpHeaders.RETRY_AFTER, String.valueOf(tooMany.retryAfter().toSeconds()))
					.contentType(MediaType.APPLICATION_JSON)
					.body(TOO_MANY_ATTEMPTS);
		};
	}

	/**
	 * Clears the auth cookie and rotates the CSRF token. Idempotent and
	 * independent of the cookie sent: no token is read, so an expired or
	 * forged cookie cannot block the logout. The JWT itself stays valid until
	 * its exp, as there is no revocation list (ADR 0012).
	 */
	@PostMapping("/api/auth/logout")
	public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
		rotateCsrfToken(request, response);
		addCookie(response, AuthCookies.clearedAuthCookie());
		return ResponseEntity.noContent().build();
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

	/**
	 * Saving no token clears the CSRF cookie; the frontend then fetches a new
	 * one from GET /api/auth/csrf.
	 */
	private void rotateCsrfToken(HttpServletRequest request, HttpServletResponse response) {
		csrfTokenRepository.saveToken(null, request, response);
	}

	/**
	 * Added to the servlet response, not set on the ResponseEntity: Spring MVC
	 * puts each entity header over the response's own, which would drop the
	 * CSRF cookie the repository has just added.
	 */
	private static void addCookie(HttpServletResponse response, ResponseCookie cookie) {
		response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
	}

	private static ResponseEntity<ErrorBody> error(HttpStatus status, ErrorBody body) {
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
	}

	/** The only error shape of these endpoints: a code, never a detail. */
	record ErrorBody(String error) {
	}
}

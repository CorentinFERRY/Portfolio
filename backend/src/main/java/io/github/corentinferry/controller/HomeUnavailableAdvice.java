package io.github.corentinferry.controller;

import io.github.corentinferry.home.HomeUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * A 503 while the profile is absent: during the first startup, before the
 * initial content is saved, or for good when the filling is disabled. No
 * Retry-After, since the end of the absence cannot be known. Nothing is
 * logged: the absence is an expected state, not a failure.
 */
@RestControllerAdvice
public class HomeUnavailableAdvice {

	private static final ErrorBody PROFILE_UNAVAILABLE = new ErrorBody("profile_unavailable");

	@ExceptionHandler(HomeUnavailableException.class)
	ResponseEntity<ErrorBody> profileUnavailable() {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON)
				.body(PROFILE_UNAVAILABLE);
	}

	/** A code, never a detail. */
	record ErrorBody(String error) {
	}
}

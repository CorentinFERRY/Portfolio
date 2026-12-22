package io.github.corentinferry.controller;

import io.github.corentinferry.selection.InvalidRepositoryIdException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * One generic 400 for every request whose body cannot be used: unreadable,
 * not sent as JSON, or rejected by validation. The messages of these
 * exceptions quote what the client sent (the parser's token, the
 * Content-Type, the rejected value), and that may be a password. Without this
 * handler, DefaultHandlerExceptionResolver would write them at WARN and
 * Boot's /error would answer instead (ADR 0014).
 *
 * <p>A malformed id in the path, of a repository or of the home content, gets
 * the same answer: it is client input too, and the client learns nothing more
 * from a finer one.
 *
 * <p>Nothing is logged on purpose, not even the exception type: the answer is
 * a client error, and the exception holds nothing the server needs.
 */
@RestControllerAdvice
public class InvalidRequestAdvice {

	private static final ErrorBody INVALID_REQUEST = new ErrorBody("invalid_request");

	@ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class,
			MethodArgumentNotValidException.class, InvalidRepositoryIdException.class,
			InvalidHomeRequestException.class})
	ResponseEntity<ErrorBody> invalidRequest() {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body(INVALID_REQUEST);
	}

	/** A code, never a detail. */
	record ErrorBody(String error) {
	}
}

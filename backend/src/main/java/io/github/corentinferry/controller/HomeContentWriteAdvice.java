package io.github.corentinferry.controller;

import io.github.corentinferry.home.BubbleNotFoundException;
import io.github.corentinferry.home.ContentLimitException;
import io.github.corentinferry.home.ContentRuleViolation;
import io.github.corentinferry.home.DuplicateBubbleException;
import io.github.corentinferry.home.HobbyNotFoundException;
import io.github.corentinferry.home.StaleOrderException;
import io.github.corentinferry.home.StepNotFoundException;
import jakarta.persistence.PersistenceException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;
import java.util.Locale;

/**
 * The answers of the controllers that write the home content, and only of
 * them, when a write is refused. The exceptions of a refusal quote the value:
 * H2 cites the refused row or the start of a text that is too long, and
 * without a handler Tomcat would write the whole stack at ERROR. So the
 * answers carry a code, never a message, and nothing logged ever holds a
 * message, a stack or a value.
 *
 * <ul>
 * <li>A content rule: 400 with the field and the rule of the violation.</li>
 * <li>An id that no bubble, no step or no main hobby has: 404.</li>
 * <li>A bubble already in its group, a group of bubbles, a timeline or a list
 * of main hobbies already full, or an order made from an outdated group of
 * bubbles, an outdated timeline or an outdated list of main hobbies: 409.</li>
 * <li>The unique constraint of the bubbles: 409. It is recognised by its name
 * only: a primary key has the same SQLState and the same kind.</li>
 * <li>Any other failure of the database: 500, with one ERROR line naming the
 * type of the root cause and its SQLState, so that a real failure still
 * leaves a trace.</li>
 * </ul>
 */
@RestControllerAdvice(annotations = HomeContentWrites.class)
public class HomeContentWriteAdvice {

	private static final Logger LOGGER = LoggerFactory.getLogger(HomeContentWriteAdvice.class);
	private static final String DUPLICATE_BUBBLE_CONSTRAINT = "uq_home_bubble_group_label_key";
	private static final ErrorBody BUBBLE_NOT_FOUND = new ErrorBody("bubble_not_found");
	private static final ErrorBody STEP_NOT_FOUND = new ErrorBody("step_not_found");
	private static final ErrorBody HOBBY_NOT_FOUND = new ErrorBody("hobby_not_found");
	private static final ErrorBody DUPLICATE_BUBBLE = new ErrorBody("duplicate_bubble");
	private static final ErrorBody LIMIT_REACHED = new ErrorBody("limit_reached");
	private static final ErrorBody STALE_ORDER = new ErrorBody("stale_order");
	private static final ErrorBody INTERNAL_ERROR = new ErrorBody("internal_error");

	@ExceptionHandler(ContentRuleViolation.class)
	ResponseEntity<InvalidContentBody> invalidContent(ContentRuleViolation violation) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
				.body(new InvalidContentBody("invalid_content", violation.field(), violation.rule().code()));
	}

	@ExceptionHandler(BubbleNotFoundException.class)
	ResponseEntity<ErrorBody> bubbleNotFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
				.body(BUBBLE_NOT_FOUND);
	}

	@ExceptionHandler(StepNotFoundException.class)
	ResponseEntity<ErrorBody> stepNotFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
				.body(STEP_NOT_FOUND);
	}

	@ExceptionHandler(HobbyNotFoundException.class)
	ResponseEntity<ErrorBody> hobbyNotFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
				.body(HOBBY_NOT_FOUND);
	}

	@ExceptionHandler(DuplicateBubbleException.class)
	ResponseEntity<ErrorBody> duplicateBubble() {
		return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
				.body(DUPLICATE_BUBBLE);
	}

	@ExceptionHandler(ContentLimitException.class)
	ResponseEntity<ErrorBody> limitReached() {
		return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
				.body(LIMIT_REACHED);
	}

	@ExceptionHandler(StaleOrderException.class)
	ResponseEntity<ErrorBody> staleOrder() {
		return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
				.body(STALE_ORDER);
	}

	/**
	 * PersistenceException too: a write through the EntityManager, outside a
	 * repository, reaches here untranslated by Spring.
	 */
	@ExceptionHandler({DataAccessException.class, PersistenceException.class})
	ResponseEntity<ErrorBody> databaseFailure(Exception failure) {
		if (isDuplicateBubble(failure)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
					.body(DUPLICATE_BUBBLE);
		}
		LOGGER.error(failureLine(failure));
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON)
				.body(INTERNAL_ERROR);
	}

	/** Walks the cause chain to the violation of Hibernate, whatever the type at its head. */
	private static boolean isDuplicateBubble(Throwable failure) {
		for (Throwable current = failure; current != null; current = current.getCause()) {
			if (current instanceof ConstraintViolationException violation) {
				String name = shortConstraintName(violation.getConstraintName());
				return name != null && DUPLICATE_BUBBLE_CONSTRAINT.equals(name.toLowerCase(Locale.ROOT));
			}
		}
		return false;
	}

	/**
	 * The first word, without the schema prefix. Hibernate cuts the name out
	 * of the database message: H2 gives "PUBLIC.UQ_... INDEX PUBLIC.UQ_..._INDEX_F",
	 * and, if its message changed, could give the refused values after it.
	 * So the name is never compared whole and never written anywhere.
	 */
	private static String shortConstraintName(String constraintName) {
		if (constraintName == null) {
			return null;
		}
		String firstWord = constraintName.strip().split("\\s", 2)[0];
		return firstWord.substring(firstWord.lastIndexOf('.') + 1);
	}

	/** The type of the root cause and the first SQLState of the chain: never a message. */
	private static String failureLine(Throwable failure) {
		Throwable root = failure;
		String sqlState = null;
		for (Throwable current = failure; current != null; current = current.getCause()) {
			root = current;
			if (sqlState == null && current instanceof SQLException sqlException) {
				sqlState = sqlException.getSQLState();
			}
		}
		String line = "Home content write failed: " + root.getClass().getSimpleName();
		return sqlState == null ? line : line + ", SQLState " + sqlState;
	}

	/** A code, never a detail. */
	record ErrorBody(String error) {
	}

	/** The field and the rule of the violation, never its value. */
	record InvalidContentBody(String error, String field, String rule) {
	}
}

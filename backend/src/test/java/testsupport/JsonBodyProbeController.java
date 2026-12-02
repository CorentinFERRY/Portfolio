package testsupport;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for the admin endpoints that will read a JSON body, so that the
 * handling of an unreadable or rejected body is proven before any of them
 * exists. Outside io.github.corentinferry on purpose, like
 * {@link AdminProbeController}: only the tests that import it see it.
 *
 * <p>The validator is a plain Spring {@link Validator} added by
 * {@code @InitBinder}, so that a rejected value raises
 * MethodArgumentNotValidException without Bean Validation on the classpath.
 */
@RestController
public class JsonBodyProbeController {

	public static final String PATH = "/api/admin/json-probe";
	/** Longer values are rejected, and the rejected value is part of the exception message. */
	public static final int MAX_SECRET_LENGTH = 16;

	/**
	 * A bean with a getter rather than a record, so that the binding result
	 * reads the rejected value through a standard property.
	 */
	public static class ProbeBody {

		private String secret;

		public String getSecret() {
			return secret;
		}

		public void setSecret(String secret) {
			this.secret = secret;
		}
	}

	@InitBinder("probeBody")
	void validator(WebDataBinder binder) {
		binder.addValidators(new SecretLengthValidator());
	}

	/** 204 when the body is read and accepted: the request reached the controller. */
	@PostMapping(PATH)
	public ResponseEntity<Void> accept(@RequestBody @Validated ProbeBody body) {
		return ResponseEntity.noContent().build();
	}

	private static final class SecretLengthValidator implements Validator {

		@Override
		public boolean supports(Class<?> type) {
			return ProbeBody.class.equals(type);
		}

		@Override
		public void validate(Object target, Errors errors) {
			String secret = ((ProbeBody) target).getSecret();
			if (secret == null || secret.length() > MAX_SECRET_LENGTH) {
				errors.rejectValue("secret", "secret.length");
			}
		}
	}
}

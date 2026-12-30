package io.github.corentinferry.config;

import io.github.corentinferry.controller.StrictJsonBody;
import io.github.corentinferry.home.StrictJson;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;

/**
 * Reads the request bodies marked {@link StrictJsonBody} with the strict JSON
 * settings, so that a body of the admin is never read as something else. It
 * is registered before the converter of Boot, which keeps every other body
 * (the login among them) and every response.
 *
 * <p>It writes nothing: responses keep the mapper of Boot. A refused body is
 * an HttpMessageNotReadableException, answered by InvalidRequestAdvice
 * without its message, which quotes the refused value.
 */
public class StrictJsonHttpMessageConverter extends JacksonJsonHttpMessageConverter {

	public StrictJsonHttpMessageConverter() {
		super(StrictJson.builder());
	}

	@Override
	public boolean canRead(ResolvableType type, MediaType mediaType) {
		return type.toClass().isAnnotationPresent(StrictJsonBody.class) && super.canRead(type, mediaType);
	}

	@Override
	public boolean canWrite(ResolvableType type, Class<?> valueClass, MediaType mediaType) {
		return false;
	}
}

package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.config.StrictJsonHttpMessageConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.SmartHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import testsupport.AdminHttp;
import testsupport.StrictBodyProbeController;
import testsupport.StrictBodyProbeController.ProbeBody;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R14, R15 and R17 of slice 11d, over real HTTP: a body marked
 * {@link StrictJsonBody} is read with the strict settings, by a converter
 * that comes before the one of Boot and writes nothing.
 *
 * <p>R15: each form that the mapper of Boot accepts or converts (experiment E1)
 * has its own case, and gets the generic 400 of InvalidRequestAdvice. The
 * valid body is the control: without it, every refusal could have another
 * cause. R17: a null number passes the reading and is refused by the content
 * rules, so that a missing value keeps its field and its rule.
 *
 * <p>Each case is one assertion over one neutral text: status, Content-Type
 * and body together.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({FixedClockConfig.class, StrictBodyProbeController.class})
class StrictJsonBodyEndpointTest {

	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";

	@LocalServerPort
	private int port;

	@Autowired
	private RequestMappingHandlerAdapter handlerAdapter;

	private String csrfToken;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void csrf() throws Exception {
		csrfToken = AdminHttp.csrfToken(port);
	}

	@Test
	void validBodyIsRead() throws Exception {
		assertEquals("204 | none | ", outcome(send("{\"year\":2020,\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	// R14: the real order is shown when the case fails.
	@Test
	void strictConverterComesBeforeTheOneOfBootAndWritesNothing() {
		List<HttpMessageConverter<?>> converters = handlerAdapter.getMessageConverters();
		int strict = indexOf(converters, StrictJsonHttpMessageConverter.class);
		int boot = indexOf(converters, JacksonJsonHttpMessageConverter.class);
		boolean writes = strict >= 0 && (writes(converters.get(strict), MediaType.APPLICATION_JSON)
				|| writes(converters.get(strict), MediaType.ALL));
		assertEquals("strict converter: true, before the one of Boot: true, writes: false",
				"strict converter: " + (strict >= 0) + ", before the one of Boot: " + (strict >= 0 && strict < boot)
						+ ", writes: " + writes,
				() -> "converters in order: " + converters.stream().map(c -> c.getClass().getSimpleName()).toList());
	}

	// R15
	@Test
	void unknownFieldIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST,
				outcome(send("{\"year\":2020,\"label\":\"A label\",\"kind\":\"EDUCATION\",\"extra\":1}")));
	}

	// R15
	@Test
	void duplicateKeyIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST,
				outcome(send("{\"year\":2020,\"year\":2021,\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	// R15
	@Test
	void textForANumberIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST, outcome(send("{\"year\":\"2020\",\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	// R15
	@Test
	void fractionForANumberIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST, outcome(send("{\"year\":2020.5,\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	// R15
	@Test
	void wholeFloatForANumberIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST, outcome(send("{\"year\":2020.0,\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	// R15
	@Test
	void numberForATextIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST, outcome(send("{\"year\":2020,\"label\":2020,\"kind\":\"EDUCATION\"}")));
	}

	// R15
	@Test
	void numberForAnEnumIsRefused() throws Exception {
		assertEquals(INVALID_REQUEST, outcome(send("{\"year\":2020,\"label\":\"A label\",\"kind\":0}")));
	}

	// R17
	@Test
	void nullNumberIsRefusedByTheContentRules() throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"probe.year\",\"rule\":\"missing\"}",
				outcome(send("{\"year\":null,\"label\":\"A label\",\"kind\":\"EDUCATION\"}")));
	}

	private static int indexOf(List<HttpMessageConverter<?>> converters, Class<?> type) {
		for (int index = 0; index < converters.size(); index++) {
			if (converters.get(index).getClass() == type) {
				return index;
			}
		}
		return -1;
	}

	/** Asked as Spring MVC asks before it writes a return value. */
	private static boolean writes(HttpMessageConverter<?> converter, MediaType mediaType) {
		return ((SmartHttpMessageConverter<?>) converter).canWrite(ResolvableType.forClass(ProbeBody.class),
				ProbeBody.class, mediaType);
	}

	private static String outcome(HttpResponse<String> response) {
		String contentType = response.headers().firstValue("Content-Type").orElse("none");
		return response.statusCode() + " | " + contentType + " | " + response.body();
	}

	private HttpResponse<String> send(String json) throws IOException, InterruptedException {
		return AdminHttp.postJson(port, StrictBodyProbeController.PATH, json, TestJwts.valid(), csrfToken);
	}
}

package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import testsupport.AdminHomeRoutes;
import testsupport.AdminHomeRoutes.Route;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * R90 of slice 11d: every path variable of the admin home routes has an
 * example value in AdminHomeRoutes. Without one, the guards that request each
 * discovered route would stop with an error; this test names the variable
 * instead.
 */
@ActiveProfiles("test")
@SpringBootTest
@Import(FixedClockConfig.class)
class AdminHomeRouteExamplesTest {

	@Autowired
	private RequestMappingHandlerMapping requestMappingHandlerMapping;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@Test
	void everyVariableHasAnExample() {
		List<String> paths = AdminHomeRoutes.discover(requestMappingHandlerMapping).stream()
				.map(Route::path)
				.filter(path -> path.contains("{"))
				.distinct()
				.toList();
		assertFalse(paths.isEmpty(), "no route with a variable under " + AdminHomeRoutes.HOME_PATH);

		List<String> withoutExample = new ArrayList<>();
		for (String path : paths) {
			try {
				AdminHomeRoutes.exampleOf(path);
			}
			catch (IllegalArgumentException missing) {
				withoutExample.add(missing.getMessage());
			}
		}
		assertEquals(List.of(), withoutExample);
	}

}

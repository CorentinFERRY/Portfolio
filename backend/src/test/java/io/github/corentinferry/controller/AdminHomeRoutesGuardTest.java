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
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import testsupport.AdminHomeRoutes;
import testsupport.AdminHomeRoutes.Route;
import testsupport.HomeWriteUnmarkedProbeController;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * R59 of slice 11d: every route of the admin home content keeps the two
 * protections that its own tests prove for today's routes. Its controller is
 * marked {@link HomeContentWrites}, so that a refused write never leaks its
 * value; the type of its @RequestBody is marked {@link StrictJsonBody} and
 * holds no primitive component, so that a missing value is refused instead of
 * read as 0 or false.
 *
 * <p>The routes come from the handler mapping of the running context
 * (AdminHomeRoutes), so that a route added later is checked without being
 * named here. The unmarked probe is imported on purpose: its path,
 * /api/admin/home-write-unmarked-probe, starts like the admin home without
 * belonging to it, and a discovery that took it would fail the first guard.
 * Each guard first checks that it has something to check.
 */
@ActiveProfiles("test")
@SpringBootTest
@Import({FixedClockConfig.class, HomeWriteUnmarkedProbeController.class})
class AdminHomeRoutesGuardTest {

	@Autowired
	private RequestMappingHandlerMapping requestMappingHandlerMapping;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	// R59, non-emptiness: the two routes of today are found.
	@Test
	void findsTheKnownRoutes() {
		List<Route> routes = AdminHomeRoutes.discover(requestMappingHandlerMapping);

		assertEquals("GET /api/admin/home: true | PUT /api/admin/home/profile: true",
				"GET /api/admin/home: " + maps(routes, RequestMethod.GET, "/api/admin/home")
						+ " | PUT /api/admin/home/profile: " + maps(routes, RequestMethod.PUT, "/api/admin/home/profile"));
	}

	// R59
	@Test
	void everyRouteIsOnAMarkedController() {
		List<Route> routes = AdminHomeRoutes.discover(requestMappingHandlerMapping);
		assertFalse(routes.isEmpty(), "no route found under " + AdminHomeRoutes.HOME_PATH);

		List<String> unmarked = new ArrayList<>();
		for (Route route : routes) {
			if (!route.controller().isAnnotationPresent(HomeContentWrites.class)) {
				unmarked.add(route.methods() + " " + route.path() + " on " + route.controller().getSimpleName());
			}
		}
		assertEquals(List.of(), unmarked);
	}

	// R59
	@Test
	void everyBodyIsStrict() {
		List<Class<?>> bodies = bodyTypes();
		assertFalse(bodies.isEmpty(), "no @RequestBody found under " + AdminHomeRoutes.HOME_PATH);

		List<String> lenient = new ArrayList<>();
		for (Class<?> body : bodies) {
			if (!body.isAnnotationPresent(StrictJsonBody.class)) {
				lenient.add(body.getSimpleName());
			}
		}
		assertEquals(List.of(), lenient);
	}

	// R59
	@Test
	void everyBodyHasNoPrimitive() {
		List<Class<?>> bodies = bodyTypes();
		assertFalse(bodies.isEmpty(), "no @RequestBody found under " + AdminHomeRoutes.HOME_PATH);

		List<String> primitives = new ArrayList<>();
		for (Class<?> body : bodies) {
			primitives.addAll(primitiveValuesOf(body));
		}
		assertEquals(List.of(), primitives);
	}

	private static boolean maps(List<Route> routes, RequestMethod method, String path) {
		return routes.stream().anyMatch(route -> route.path().equals(path) && route.methods().contains(method));
	}

	private List<Class<?>> bodyTypes() {
		return AdminHomeRoutes.discover(requestMappingHandlerMapping).stream()
				.map(Route::bodyType)
				.filter(Objects::nonNull)
				.distinct()
				.toList();
	}

	/** The components of a record, or the instance fields of any other class, whose type is primitive. */
	private static List<String> primitiveValuesOf(Class<?> body) {
		List<String> primitives = new ArrayList<>();
		if (body.isRecord()) {
			for (RecordComponent component : body.getRecordComponents()) {
				if (component.getType().isPrimitive()) {
					primitives.add(body.getSimpleName() + "." + component.getName() + ": " + component.getType());
				}
			}
			return primitives;
		}
		for (Field field : body.getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers()) && field.getType().isPrimitive()) {
				primitives.add(body.getSimpleName() + "." + field.getName() + ": " + field.getType());
			}
		}
		return primitives;
	}
}

package testsupport;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The routes of the admin home content, as the running context maps them, so
 * that the guards of slice 11d (R55 to R59) cover a route added later without
 * being told about it. One discovery for AdminHomeSecurityTest and
 * AdminHomeRoutesGuardTest, never two copies. No assertion here: the tests
 * check what it finds, emptiness included.
 *
 * <p>A route belongs to the admin home when its path is /api/admin/home itself
 * or starts with /api/admin/home/. The slash is required: the probes of the
 * tests, such as /api/admin/home-write-probe/, share the start of the path
 * without being routes of the home content.
 */
public final class AdminHomeRoutes {

	public static final String HOME_PATH = "/api/admin/home";

	/**
	 * The methods each route is meant to serve, written by hand and never read
	 * from the discovered routes: a list computed from the mapping would follow
	 * a wrongly added method instead of refusing it.
	 */
	public static final Map<String, Set<HttpMethod>> INTENDED = Map.ofEntries(
			Map.entry("/api/admin/home", Set.of(HttpMethod.GET)),
			Map.entry("/api/admin/home/profile", Set.of(HttpMethod.PUT)),
			Map.entry("/api/admin/home/bubbles", Set.of(HttpMethod.POST)),
			Map.entry("/api/admin/home/bubbles/{id}", Set.of(HttpMethod.PUT, HttpMethod.DELETE)),
			Map.entry("/api/admin/home/bubbles/groups/{group}/order", Set.of(HttpMethod.PUT)),
			Map.entry("/api/admin/home/steps", Set.of(HttpMethod.POST)),
			Map.entry("/api/admin/home/steps/{id}", Set.of(HttpMethod.PUT, HttpMethod.DELETE)),
			Map.entry("/api/admin/home/hobbies", Set.of(HttpMethod.POST)),
			Map.entry("/api/admin/home/hobbies/{id}", Set.of(HttpMethod.PUT, HttpMethod.DELETE)),
			Map.entry("/api/admin/home/order/hobbies", Set.of(HttpMethod.PUT)),
			Map.entry("/api/admin/home/order/steps", Set.of(HttpMethod.PUT)));

	private static final Pattern VARIABLE = Pattern.compile("\\{([^/{}]+)}");

	/** A valid value for each path variable, so that a request reaches the declared route. */
	private static final Map<String, String> EXAMPLES = Map.of("id", "1", "group", "TOOL");

	private AdminHomeRoutes() {
	}

	/**
	 * One mapped path of the admin home, with the methods its mapping names
	 * (an empty set would mean every method), the class of its controller and
	 * the type of its @RequestBody, or null when it reads no body.
	 */
	public record Route(String path, Set<RequestMethod> methods, Class<?> controller, Class<?> bodyType) {
	}

	/** Every route of the admin home, sorted by path, then by methods (in the order of RequestMethod). */
	public static List<Route> discover(RequestMappingHandlerMapping handlerMapping) {
		List<Route> routes = new ArrayList<>();
		for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
			HandlerMethod handler = entry.getValue();
			Set<RequestMethod> methods = methodsOf(entry.getKey());
			for (String path : entry.getKey().getPatternValues()) {
				if (isAdminHomePath(path)) {
					routes.add(new Route(path, methods, handler.getBeanType(), bodyTypeOf(handler)));
				}
			}
		}
		routes.sort(Comparator.comparing(Route::path).thenComparing(route -> route.methods().toString()));
		return List.copyOf(routes);
	}

	/**
	 * The path with an example value in place of each variable, ready to be
	 * requested. A variable without an example is an error: the guards would
	 * otherwise send a request that no route answers.
	 */
	public static String exampleOf(String path) {
		return VARIABLE.matcher(path).replaceAll(variable -> {
			String example = EXAMPLES.get(variable.group(1));
			if (example == null) {
				throw new IllegalArgumentException("no example value for the path variable " + variable.group() + " of " + path);
			}
			return example;
		});
	}

	private static boolean isAdminHomePath(String path) {
		return path.equals(HOME_PATH) || path.startsWith(HOME_PATH + "/");
	}

	private static Set<RequestMethod> methodsOf(RequestMappingInfo info) {
		Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
		return methods.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(methods));
	}

	private static Class<?> bodyTypeOf(HandlerMethod handler) {
		for (MethodParameter parameter : handler.getMethodParameters()) {
			if (parameter.hasParameterAnnotation(RequestBody.class)) {
				return parameter.getParameterType();
			}
		}
		return null;
	}
}

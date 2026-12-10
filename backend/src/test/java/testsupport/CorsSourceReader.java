package testsupport;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.util.ServletRequestPathUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * Gives the tests the CORS source of the security chain, to ask it which
 * configuration covers a path. There is no CorsConfigurationSource bean: the
 * source lives in the chain's CorsFilter only.
 */
public final class CorsSourceReader {

	private CorsSourceReader() {
	}

	/**
	 * Reads the private field configSource of Spring's CorsFilter, an internal
	 * detail. If Spring renames it, getField throws and the test ends in an
	 * error, never in a false green. Rejected alternative: exposing the source
	 * as a @Bean in SecurityConfig, a change to the security configuration for
	 * little gain.
	 */
	public static CorsConfigurationSource corsSourceOf(FilterChainProxy filterChainProxy) {
		List<CorsFilter> corsFilters = filterChainProxy.getFilterChains().stream()
				.flatMap(chain -> chain.getFilters().stream())
				.filter(CorsFilter.class::isInstance)
				.map(CorsFilter.class::cast)
				.toList();
		assertEquals(1, corsFilters.size(), () -> "CORS filters in the security chain: " + corsFilters.size());
		Object source = ReflectionTestUtils.getField(corsFilters.get(0), "configSource");
		assertInstanceOf(CorsConfigurationSource.class, source, "the CorsFilter holds no CORS source");
		return (CorsConfigurationSource) source;
	}

	/** A request whose path is already parsed, as the source expects it. */
	public static MockHttpServletRequest parsedRequest(String method, String path) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		ServletRequestPathUtils.parseAndCache(request);
		return request;
	}
}

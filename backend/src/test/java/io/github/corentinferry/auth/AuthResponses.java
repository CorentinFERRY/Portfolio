package io.github.corentinferry.auth;

import org.junit.jupiter.params.provider.Arguments;

import java.net.http.HttpResponse;
import java.util.stream.Stream;

/**
 * The 204, 401 and 403 answers of the three auth routes, csrf, login and
 * logout, plus the 401 of me and the 400 of an unreadable login body, each
 * produced the way a browser or a foreign page would produce it. Shared by
 * the header and the session characterizations, so that both cover exactly
 * the same responses.
 */
final class AuthResponses {

	@FunctionalInterface
	interface Call {
		HttpResponse<String> send(AuthHttp http) throws Exception;
	}

	private AuthResponses() {
	}

	static Stream<Arguments> all() {
		return Stream.of(
				Arguments.of("GET csrf", 204, call(AuthHttp::csrfResponse)),
				Arguments.of("POST csrf with CSRF, denied by default", 403,
						call(http -> http.postWithCsrf(AuthHttp.CSRF, null, ""))),
				Arguments.of("POST login valid", 204,
						call(http -> http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD)))),
				Arguments.of("POST login wrong password", 401,
						call(http -> http.login(
								AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD + "-wrong")))),
				Arguments.of("POST login unreadable body", 400,
						call(http -> http.postWithCsrf(AuthHttp.LOGIN, AuthHttp.JSON, "{"))),
				Arguments.of("POST login without CSRF", 403,
						call(http -> http.post(AuthHttp.LOGIN, AuthHttp.JSON,
								AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD), null, null))),
				Arguments.of("POST logout with CSRF", 204,
						call(http -> http.postWithCsrf(AuthHttp.LOGOUT, null, ""))),
				Arguments.of("POST logout without CSRF", 403,
						call(http -> http.post(AuthHttp.LOGOUT, null, "", null, null))),
				Arguments.of("GET me without cookie", 401,
						call(http -> http.get(AuthHttp.ME))));
	}

	/** Lets a lambda be a named argument of a parameterized test. */
	private static Call call(Call call) {
		return call;
	}
}

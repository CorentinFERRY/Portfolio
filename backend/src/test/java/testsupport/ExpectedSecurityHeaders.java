package testsupport;

/**
 * Security header values the tests expect. The value is written here, not
 * read from SecurityConfig: a test that reused the production constant would
 * follow any change to it and could never fail.
 */
public final class ExpectedSecurityHeaders {

	public static final String API_CSP =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

	private ExpectedSecurityHeaders() {
	}
}

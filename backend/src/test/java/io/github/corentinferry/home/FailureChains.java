package io.github.corentinferry.home;

/**
 * The whole cause chain of an exception, down to the root cause, for the
 * failure messages of the home tests that hold no secret.
 */
final class FailureChains {

	private FailureChains() {
	}

	static String causeChain(Throwable throwable) {
		StringBuilder chain = new StringBuilder();
		for (Throwable current = throwable; current != null; current = current.getCause()) {
			if (!chain.isEmpty()) {
				chain.append(" <- ");
			}
			chain.append(current);
		}
		return chain.toString();
	}

}

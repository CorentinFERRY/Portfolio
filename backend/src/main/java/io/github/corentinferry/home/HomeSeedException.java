package io.github.corentinferry.home;

/**
 * An initial home content that is refused. The message names a place and a
 * rule only, and there is no cause: the content may be personal, and the
 * exceptions of the JSON parser quote the refused value.
 */
public class HomeSeedException extends RuntimeException {

	public HomeSeedException(String message) {
		super(message);
	}

}

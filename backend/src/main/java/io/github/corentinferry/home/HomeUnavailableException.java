package io.github.corentinferry.home;

/**
 * The home content cannot be read: the profile is absent, either while the
 * first startup is still filling the database or because the filling is
 * disabled. The message is fixed and holds no value.
 */
public class HomeUnavailableException extends RuntimeException {

	public HomeUnavailableException() {
		super("home profile absent");
	}

}

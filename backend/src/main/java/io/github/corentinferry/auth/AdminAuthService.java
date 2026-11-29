package io.github.corentinferry.auth;

import io.github.corentinferry.config.AdminAuthProperties;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * Checks the credentials of the single admin.
 *
 * <p>The DaoAuthenticationProvider is local, not a bean: a published
 * provider, manager or UserDetailsService would be adopted by Spring Security
 * as the global authentication, and Boot would stop backing off. It brings
 * the timing protection: for an unknown user it still checks the password,
 * against a dummy hash made by the same encoder, so at the same cost.
 */
@Service
public class AdminAuthService {

	private final DaoAuthenticationProvider provider;

	public AdminAuthService(AdminAuthProperties properties, PasswordEncoder passwordEncoder) {
		provider = new DaoAuthenticationProvider(username -> loadAdmin(properties, username));
		provider.setPasswordEncoder(passwordEncoder);
	}

	/** The admin username when the credentials are valid, empty otherwise, whatever the reason. */
	public Optional<String> authenticate(LoginRequest request) {
		if (!request.isWellFormed()) {
			return Optional.empty();
		}
		try {
			return Optional.of(provider.authenticate(
					UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()))
					.getName());
		} catch (BadCredentialsException e) {
			// The provider also reports an unknown user as bad credentials.
			return Optional.empty();
		}
	}

	private static UserDetails loadAdmin(AdminAuthProperties properties, String username) {
		// Constant-time on equal lengths; a length difference can still show
		// through the timing (LIMITE of the slice 9 ADR).
		if (!MessageDigest.isEqual(bytes(username), bytes(properties.adminUsername()))) {
			throw new UsernameNotFoundException("unknown user");
		}
		return User.withUsername(properties.adminUsername())
				.password(properties.adminPasswordHash())
				.build();
	}

	private static byte[] bytes(String value) {
		return value.getBytes(StandardCharsets.UTF_8);
	}
}

package io.github.corentinferry.auth;

import io.github.corentinferry.config.AdminAuthProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The encoder that checks the admin password. A bean so that a test can spy
 * on it and prove that every login, known user or not, costs one BCrypt check.
 */
@Configuration(proxyBeanMethods = false)
public class AdminPasswordConfig {

	/**
	 * The cost is read from the configured hash, not left at the default of 10:
	 * the encoder also hashes the dummy password of unknown users, which must
	 * take as long to check as the real one.
	 */
	@Bean
	PasswordEncoder passwordEncoder(AdminAuthProperties properties) {
		return new BCryptPasswordEncoder(properties.adminPasswordHashCost());
	}
}

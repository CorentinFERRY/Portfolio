package io.github.corentinferry.auth;

import io.github.corentinferry.config.AdminAuthProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Clock;
import java.time.Duration;

/**
 * Verifies the admin JWT: HS256 only, signed with the configured secret,
 * issued by this backend for the configured admin, and not expired.
 */
@Configuration(proxyBeanMethods = false)
public class JwtConfig {

	/** Value of the iss claim, set by this backend when it issues a token. */
	public static final String ISSUER = "portfolio-backend";

	/** Injected so that tests can freeze time when checking exp and nbf. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	JwtDecoder jwtDecoder(AdminAuthProperties properties, Clock clock) {
		// A single algorithm: a token announcing any other one (none, HS512,
		// RS256...) finds no key and is rejected before any signature check.
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(properties.jwtSigningKey())
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				timestampValidator(clock),
				new JwtIssuerValidator(ISSUER),
				new JwtClaimValidator<String>(JwtClaimNames.SUB, properties.adminUsername()::equals)));
		return decoder;
	}

	private static JwtTimestampValidator timestampValidator(Clock clock) {
		// No clock skew: the same process issues and checks the token, so there
		// is no drift between machines to absorb. Spring's default is 60 s.
		JwtTimestampValidator validator = new JwtTimestampValidator(Duration.ZERO);
		validator.setClock(clock);
		// Spring accepts a token without exp by default; such a token would never expire.
		validator.setAllowEmptyExpiryClaim(false);
		return validator;
	}
}

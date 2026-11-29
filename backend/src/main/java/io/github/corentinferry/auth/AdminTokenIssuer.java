package io.github.corentinferry.auth;

import io.github.corentinferry.config.AdminAuthProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Issues the admin JWT that {@link JwtConfig} verifies: HS256 with the same
 * secret, the same issuer, and the same clock, so that exp is computed on the
 * time the decoder checks it against.
 *
 * <p>Exactly iss, sub, iat and exp: nothing else goes into a cookie the
 * browser keeps. iat is set here because the decoder does not require it.
 */
@Component
public class AdminTokenIssuer {

	private final JwtEncoder encoder;
	private final Clock clock;
	private final Duration ttl;

	public AdminTokenIssuer(AdminAuthProperties properties, Clock clock) {
		// Local, not a bean: nothing else in the application may sign tokens.
		this.encoder = NimbusJwtEncoder.withSecretKey(properties.jwtSigningKey())
				.algorithm(MacAlgorithm.HS256)
				.build();
		this.clock = clock;
		this.ttl = Duration.ofMinutes(properties.tokenTtlMinutes());
	}

	public String issue(String username) {
		Instant now = clock.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(JwtConfig.ISSUER)
				.subject(username)
				.issuedAt(now)
				.expiresAt(now.plus(ttl))
				.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}

	/** Lifetime of the token, also the Max-Age of the cookie that carries it. */
	public Duration ttl() {
		return ttl;
	}
}

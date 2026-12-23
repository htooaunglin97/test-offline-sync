package com.fieldsync.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.security.JwtProperties;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues short-lived RS256 access tokens. Claims: subject = user id, {@code did} = device id,
 * plus issuer, audience, issued-at, expiry, and a unique token id.
 */
@Service
public class JwtTokenService {

	public record IssuedAccessToken(String value, long expiresInSeconds) {
	}

	private final JwtEncoder encoder;
	private final JwtProperties properties;
	private final Clock clock;

	public JwtTokenService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
		this.encoder = encoder;
		this.properties = properties;
		this.clock = clock;
	}

	public IssuedAccessToken issue(User user, Device device) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(properties.getAccessTokenTtl());

		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(properties.getIssuer())
			.audience(List.of(properties.getAudience()))
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(expiresAt)
			.id(UUID.randomUUID().toString())
			.claim("did", device.getId().toString())
			.build();

		JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
		String tokenValue = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new IssuedAccessToken(tokenValue, properties.getAccessTokenTtl().toSeconds());
	}

}

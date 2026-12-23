package com.fieldsync.auth.infrastructure.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Password hashing and JWT codec configuration.
 */
@Configuration(proxyBeanMethods = false)
public class JwtConfiguration {

	/**
	 * Argon2id with 16 KiB salt, 32-byte hash, 1 lane, 16 MiB memory, 2 iterations.
	 * Parameters are embedded in the encoded hash, so they can be increased later without
	 * invalidating existing passwords.
	 */
	@Bean
	public PasswordEncoder passwordEncoder() {
		return new Argon2PasswordEncoder(16, 32, 1, 16384, 2);
	}

	@Bean
	public JwtEncoder jwtEncoder(SigningKeyProvider keys) {
		return NimbusJwtEncoder.withKeyPair(keys.getPublicKey(), keys.getPrivateKey()).build();
	}

	@Bean
	public JwtDecoder jwtDecoder(SigningKeyProvider keys, JwtProperties properties,
			AccountStatusValidator accountStatusValidator) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.getPublicKey())
			.signatureAlgorithm(SignatureAlgorithm.RS256)
			.build();

		OAuth2TokenValidator<Jwt> withIssuer = JwtValidators.createDefaultWithIssuer(properties.getIssuer());
		OAuth2TokenValidator<Jwt> audienceValidator = token -> {
			List<String> audience = token.getAudience();
			if (audience != null && audience.contains(properties.getAudience())) {
				return OAuth2TokenValidatorResult.success();
			}
			return OAuth2TokenValidatorResult.failure(
					new OAuth2Error("invalid_token", "The required audience is missing", null));
		};

		decoder.setJwtValidator(
				new DelegatingOAuth2TokenValidator<>(withIssuer, audienceValidator, accountStatusValidator));
		return decoder;
	}

}

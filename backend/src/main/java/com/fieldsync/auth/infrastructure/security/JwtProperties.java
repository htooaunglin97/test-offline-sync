package com.fieldsync.auth.infrastructure.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.jwt")
public class JwtProperties {

	/** JWT issuer claim and expected issuer during validation. */
	private String issuer = "fieldsync-backend";

	/** JWT audience claim and required audience during validation. */
	private String audience = "fieldsync-web";

	/** Lifetime of access tokens. */
	private Duration accessTokenTtl = Duration.ofMinutes(15);

	/** Lifetime of refresh tokens (sliding: each rotation issues a fresh token with this lifetime). */
	private Duration refreshTokenTtl = Duration.ofDays(30);

	/** Optional PEM file containing a PKCS#8 RSA private key. */
	private String privateKeyPath;

	/** Optional PEM file containing an X.509 RSA public key. */
	private String publicKeyPath;

	public String getIssuer() {
		return issuer;
	}

	public void setIssuer(String issuer) {
		this.issuer = issuer;
	}

	public String getAudience() {
		return audience;
	}

	public void setAudience(String audience) {
		this.audience = audience;
	}

	public Duration getAccessTokenTtl() {
		return accessTokenTtl;
	}

	public void setAccessTokenTtl(Duration accessTokenTtl) {
		this.accessTokenTtl = accessTokenTtl;
	}

	public Duration getRefreshTokenTtl() {
		return refreshTokenTtl;
	}

	public void setRefreshTokenTtl(Duration refreshTokenTtl) {
		this.refreshTokenTtl = refreshTokenTtl;
	}

	public String getPrivateKeyPath() {
		return privateKeyPath;
	}

	public void setPrivateKeyPath(String privateKeyPath) {
		this.privateKeyPath = privateKeyPath;
	}

	public String getPublicKeyPath() {
		return publicKeyPath;
	}

	public void setPublicKeyPath(String publicKeyPath) {
		this.publicKeyPath = publicKeyPath;
	}

}

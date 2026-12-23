package com.fieldsync.auth.infrastructure.security;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Supplies the RSA key pair used to sign and verify access tokens. Production-like environments
 * configure PEM files; with no configuration an ephemeral 2048-bit key pair is generated so local
 * development and tests work out of the box. Ephemeral keys mean access tokens do not survive a
 * restart, which is harmless because clients refresh through the database-backed refresh cookie.
 */
@Component
public class SigningKeyProvider {

	private static final Logger log = LoggerFactory.getLogger(SigningKeyProvider.class);

	private final RSAPublicKey publicKey;
	private final RSAPrivateKey privateKey;

	public SigningKeyProvider(JwtProperties properties) {
		boolean hasPrivate = StringUtils.hasText(properties.getPrivateKeyPath());
		boolean hasPublic = StringUtils.hasText(properties.getPublicKeyPath());
		if (hasPrivate != hasPublic) {
			throw new IllegalStateException(
					"app.security.jwt.private-key-path and app.security.jwt.public-key-path must be configured together");
		}
		if (hasPrivate) {
			this.publicKey = readPublicKey(Path.of(properties.getPublicKeyPath()));
			this.privateKey = readPrivateKey(Path.of(properties.getPrivateKeyPath()));
			log.info("Loaded JWT signing keys from configured PEM files");
		}
		else {
			KeyPair pair = generateKeyPair();
			this.publicKey = (RSAPublicKey) pair.getPublic();
			this.privateKey = (RSAPrivateKey) pair.getPrivate();
			log.warn("No JWT signing keys configured; generated an ephemeral RSA key pair. "
					+ "Access tokens will not survive a restart.");
		}
	}

	public RSAPublicKey getPublicKey() {
		return publicKey;
	}

	public RSAPrivateKey getPrivateKey() {
		return privateKey;
	}

	private static KeyPair generateKeyPair() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return generator.generateKeyPair();
		}
		catch (Exception ex) {
			throw new IllegalStateException("Unable to generate RSA key pair for JWT signing", ex);
		}
	}

	private static RSAPrivateKey readPrivateKey(Path path) {
		try {
			byte[] der = decodePem(Files.readString(path));
			return (RSAPrivateKey) KeyFactory.getInstance("RSA")
				.generatePrivate(new PKCS8EncodedKeySpec(der));
		}
		catch (Exception ex) {
			throw new IllegalStateException("Unable to load JWT private key from " + path, ex);
		}
	}

	private static RSAPublicKey readPublicKey(Path path) {
		try {
			byte[] der = decodePem(Files.readString(path));
			return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
		}
		catch (Exception ex) {
			throw new IllegalStateException("Unable to load JWT public key from " + path, ex);
		}
	}

	private static byte[] decodePem(String pem) {
		String body = pem.replaceAll("-----BEGIN [A-Z ]+-----", "")
			.replaceAll("-----END [A-Z ]+-----", "");
		return Base64.getMimeDecoder().decode(body);
	}

}

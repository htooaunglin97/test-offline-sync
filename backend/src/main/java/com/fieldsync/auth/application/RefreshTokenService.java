package com.fieldsync.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.RefreshToken;
import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.RefreshTokenRepository;
import com.fieldsync.auth.infrastructure.security.JwtProperties;
import com.fieldsync.common.audit.AuditService;
import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * Manages opaque refresh tokens and their rotation families.
 *
 * <p>Only SHA-256 hashes are stored. Every refresh rotates the token (single use). Presenting an
 * already used or revoked token is treated as theft or a client bug: the whole family is revoked.
 * Rotation must run inside the caller's transaction; callers must not roll back on
 * {@link ApiException} so that reuse detection and family revocation are persisted.
 */
@Service
public class RefreshTokenService {

	public record RefreshRotation(User user, Device device, String rawToken) {
	}

	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private static final int TOKEN_BYTES = 32;

	private final RefreshTokenRepository tokens;
	private final AuditService audit;
	private final JwtProperties properties;

	public RefreshTokenService(RefreshTokenRepository tokens, AuditService audit, JwtProperties properties) {
		this.tokens = tokens;
		this.audit = audit;
		this.properties = properties;
	}

	/** Starts a new rotation family for a freshly authenticated device session. */
	public String issueNewFamily(User user, Device device, Instant now) {
		return issueToken(user, device, UUID.randomUUID(), now).rawToken();
	}

	/**
	 * Validates and rotates a refresh token. Expects an active transaction that does not roll back
	 * on {@link ApiException}, because a detected reuse or expiry must persist its revocation.
	 */
	public RefreshRotation rotate(String rawToken, Instant now) {
		RefreshToken token = tokens.findByTokenHashForUpdate(hash(rawToken))
			.orElseThrow(() -> new ApiException(ErrorCode.AUTH_REFRESH_INVALID,
					"The refresh session is invalid. Please sign in again."));

		UUID userId = token.getUser().getId();
		UUID deviceId = token.getDevice().getId();
		UUID familyId = token.getFamilyId();
		User user = token.getUser();
		Device device = token.getDevice();

		// Device and account state are checked first so a revoked device receives a precise error
		// even though revoking the device also revoked its refresh tokens.
		if (!device.isActive()) {
			throw new ApiException(ErrorCode.AUTH_DEVICE_REVOKED,
					"This device has been revoked. Sign in again to register it.");
		}
		if (!user.isActive()) {
			throw new ApiException(ErrorCode.AUTH_ACCOUNT_DISABLED, "This account has been disabled.");
		}
		if (token.isUsed() || token.isRevoked()) {
			tokens.revokeFamily(familyId, now);
			audit.record(null, userId, deviceId, "REFRESH_TOKEN_REUSE_DETECTED", "USER", userId,
					Map.of("familyId", familyId.toString()));
			throw new ApiException(ErrorCode.AUTH_REFRESH_REUSED,
					"The refresh session is no longer valid. Please sign in again.");
		}
		if (token.isExpired(now)) {
			token.revoke(now);
			throw new ApiException(ErrorCode.AUTH_REFRESH_EXPIRED,
					"The refresh session has expired. Please sign in again.");
		}

		token.markUsed(now);
		IssuedRefreshToken replacement = issueToken(user, device, familyId, now);
		token.linkReplacement(replacement.id());
		device.markSeen(now);
		return new RefreshRotation(user, device, replacement.rawToken());
	}

	/** Revokes the family of the supplied token, if it exists. Used by logout. */
	public void revokeFamilyForRawToken(String rawToken, Instant now) {
		if (rawToken == null || rawToken.isBlank()) {
			return;
		}
		RefreshToken token = tokens.findByTokenHashForUpdate(hash(rawToken)).orElse(null);
		if (token == null) {
			return;
		}
		UUID userId = token.getUser().getId();
		UUID deviceId = token.getDevice().getId();
		UUID familyId = token.getFamilyId();
		tokens.revokeFamily(familyId, now);
		audit.record(null, userId, deviceId, "LOGOUT", "USER", userId, Map.of("familyId", familyId.toString()));
	}

	private IssuedRefreshToken issueToken(User user, Device device, UUID familyId, Instant now) {
		byte[] bytes = new byte[TOKEN_BYTES];
		SECURE_RANDOM.nextBytes(bytes);
		String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		UUID id = UUID.randomUUID();
		RefreshToken token = RefreshToken.issue(id, user, device, familyId, hash(rawToken), now,
				now.plus(properties.getRefreshTokenTtl()));
		tokens.save(token);
		return new IssuedRefreshToken(id, rawToken);
	}

	static String hash(String rawToken) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is not available", ex);
		}
	}

	private record IssuedRefreshToken(UUID id, String rawToken) {
	}

}

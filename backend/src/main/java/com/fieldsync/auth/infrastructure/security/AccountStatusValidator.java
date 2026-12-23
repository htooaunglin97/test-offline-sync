package com.fieldsync.auth.infrastructure.security;

import java.util.UUID;

import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.DeviceRepository;
import com.fieldsync.auth.infrastructure.UserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Adds account and device state to stateless access-token validation. A valid signature is
 * not enough: the account must still be active and the device referenced by the {@code did}
 * claim must still be registered and not revoked. This makes device revocation effective on
 * the next request rather than after the access token expires.
 */
@Component
public class AccountStatusValidator implements OAuth2TokenValidator<Jwt> {

	private final UserRepository users;
	private final DeviceRepository devices;

	public AccountStatusValidator(UserRepository users, DeviceRepository devices) {
		this.users = users;
		this.devices = devices;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt token) {
		UUID userId = parseUuid(token.getSubject());
		UUID deviceId = parseUuid(token.getClaimAsString("did"));
		if (userId == null || deviceId == null) {
			return failure("Token is missing account or device identity");
		}
		User user = users.findById(userId).orElse(null);
		if (user == null || !user.isActive()) {
			return failure("Account is disabled or unavailable");
		}
		Device device = devices.findByIdAndUserId(deviceId, userId).orElse(null);
		if (device == null || !device.isActive()) {
			return failure("Device is revoked or not registered");
		}
		return OAuth2TokenValidatorResult.success();
	}

	private static OAuth2TokenValidatorResult failure(String description) {
		return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
	}

	private static UUID parseUuid(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}

package com.fieldsync.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.DeviceStatus;
import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.DeviceRepository;
import com.fieldsync.auth.infrastructure.RefreshTokenRepository;
import com.fieldsync.auth.infrastructure.UserRepository;
import com.fieldsync.common.audit.AuditService;
import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeviceService {

	public record DeviceRegistration(Device device, boolean created) {
	}

	private final DeviceRepository devices;
	private final UserRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final AuditService audit;
	private final Clock clock;

	public DeviceService(DeviceRepository devices, UserRepository users, RefreshTokenRepository refreshTokens,
			AuditService audit, Clock clock) {
		this.devices = devices;
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.audit = audit;
		this.clock = clock;
	}

	/**
	 * Returns the active device for this user and browser installation, updating its metadata,
	 * or registers a new active device when none exists (including after an earlier revocation).
	 */
	@Transactional
	public DeviceRegistration registerOrUpdate(UUID userId, UUID installId, String name, String platform,
			String appVersion) {
		User user = users.findById(userId)
			.orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND, "User account was not found."));
		Instant now = clock.instant();

		return devices.findByUserIdAndInstallIdAndStatus(userId, installId, DeviceStatus.ACTIVE)
			.map(existing -> {
				existing.updateMetadata(name, platform, appVersion, now);
				return new DeviceRegistration(existing, false);
			})
			.orElseGet(() -> {
				Device device = Device.register(UUID.randomUUID(), user, installId, name, platform, appVersion, now);
				devices.save(device);
				audit.record(null, userId, device.getId(), "DEVICE_REGISTERED", "DEVICE", device.getId(), Map.of());
				return new DeviceRegistration(device, true);
			});
	}

	@Transactional(readOnly = true)
	public List<Device> listDevices(UUID userId) {
		return devices.findByUserIdOrderByCreatedAtDesc(userId);
	}

	/**
	 * Revokes a device owned by the user and all of its unused refresh tokens. Idempotent when the
	 * device is already revoked; a device owned by someone else is reported as not found.
	 */
	@Transactional
	public void revoke(UUID userId, UUID deviceId) {
		Device device = devices.findByIdAndUserId(deviceId, userId)
			.orElseThrow(() -> new ApiException(ErrorCode.DEVICE_NOT_FOUND, "Device was not found."));
		if (!device.isActive()) {
			return;
		}
		Instant now = clock.instant();
		device.revoke(now);
		refreshTokens.revokeActiveForDevice(deviceId, now);
		audit.record(null, userId, deviceId, "DEVICE_REVOKED", "DEVICE", deviceId, Map.of());
	}

}

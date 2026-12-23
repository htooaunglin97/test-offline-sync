package com.fieldsync.auth.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.fieldsync.auth.domain.Device;

public record DeviceView(UUID id, String name, String platform, String appVersion, String status, Instant createdAt,
		Instant lastSeenAt, Instant revokedAt) {

	public static DeviceView from(Device device) {
		return new DeviceView(device.getId(), device.getName(), device.getPlatform(), device.getAppVersion(),
				device.getStatus().name(), device.getCreatedAt(), device.getLastSeenAt(), device.getRevokedAt());
	}

}

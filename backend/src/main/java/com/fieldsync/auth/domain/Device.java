package com.fieldsync.auth.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A browser installation registered to a user. A user may have several active devices;
 * revoking one keeps the row as history while blocking its sessions.
 */
@Entity
@Table(name = "devices")
public class Device {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "install_id", nullable = false)
	private UUID installId;

	@Column(length = 100)
	private String name;

	@Column(length = 40)
	private String platform;

	@Column(name = "app_version", length = 30)
	private String appVersion;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DeviceStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "last_seen_at", nullable = false)
	private Instant lastSeenAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	protected Device() {
	}

	public static Device register(UUID id, User user, UUID installId, String name, String platform, String appVersion,
			Instant now) {
		Device device = new Device();
		device.id = id;
		device.user = user;
		device.installId = installId;
		device.name = normalize(name);
		device.platform = normalize(platform);
		device.appVersion = normalize(appVersion);
		device.status = DeviceStatus.ACTIVE;
		device.createdAt = now;
		device.lastSeenAt = now;
		return device;
	}

	public void updateMetadata(String name, String platform, String appVersion, Instant now) {
		if (name != null && !name.isBlank()) {
			this.name = name.trim();
		}
		if (platform != null && !platform.isBlank()) {
			this.platform = platform.trim();
		}
		if (appVersion != null && !appVersion.isBlank()) {
			this.appVersion = appVersion.trim();
		}
		this.lastSeenAt = now;
	}

	public void markSeen(Instant now) {
		this.lastSeenAt = now;
	}

	public void revoke(Instant now) {
		if (status == DeviceStatus.REVOKED) {
			return;
		}
		this.status = DeviceStatus.REVOKED;
		this.revokedAt = now;
	}

	public boolean isActive() {
		return status == DeviceStatus.ACTIVE;
	}

	private static String normalize(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	public UUID getId() {
		return id;
	}

	public User getUser() {
		return user;
	}

	public UUID getInstallId() {
		return installId;
	}

	public String getName() {
		return name;
	}

	public String getPlatform() {
		return platform;
	}

	public String getAppVersion() {
		return appVersion;
	}

	public DeviceStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getLastSeenAt() {
		return lastSeenAt;
	}

	public Instant getRevokedAt() {
		return revokedAt;
	}

}

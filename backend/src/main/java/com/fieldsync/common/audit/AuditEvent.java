package com.fieldsync.common.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Append-only security and data-change audit record. Metadata holds identifiers and outcome
 * codes only; it must never contain credentials, tokens, or record content.
 */
@Entity
@Table(name = "audit_events")
public class AuditEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "workspace_id")
	private UUID workspaceId;

	@Column(name = "actor_user_id")
	private UUID actorUserId;

	@Column(name = "device_id")
	private UUID deviceId;

	@Column(nullable = false, length = 80)
	private String action;

	@Column(name = "entity_type", length = 40)
	private String entityType;

	@Column(name = "entity_id")
	private UUID entityId;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private Map<String, Object> metadata;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected AuditEvent() {
	}

	public static AuditEvent record(UUID workspaceId, UUID actorUserId, UUID deviceId, String action, String entityType,
			UUID entityId, Map<String, Object> metadata, Instant now) {
		AuditEvent event = new AuditEvent();
		event.workspaceId = workspaceId;
		event.actorUserId = actorUserId;
		event.deviceId = deviceId;
		event.action = action;
		event.entityType = entityType;
		event.entityId = entityId;
		event.metadata = (metadata == null) ? new LinkedHashMap<>() : new LinkedHashMap<>(metadata);
		event.createdAt = now;
		return event;
	}

	public Long getId() {
		return id;
	}

	public UUID getWorkspaceId() {
		return workspaceId;
	}

	public UUID getActorUserId() {
		return actorUserId;
	}

	public UUID getDeviceId() {
		return deviceId;
	}

	public String getAction() {
		return action;
	}

	public String getEntityType() {
		return entityType;
	}

	public UUID getEntityId() {
		return entityId;
	}

	public Map<String, Object> getMetadata() {
		return metadata;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}

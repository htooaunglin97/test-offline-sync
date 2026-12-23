package com.fieldsync.workspace.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "workspaces")
public class Workspace {

	@Id
	private UUID id;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(name = "owner_user_id", nullable = false)
	private UUID ownerUserId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Workspace() {
	}

	public static Workspace create(UUID id, String name, UUID ownerUserId, Instant now) {
		Workspace workspace = new Workspace();
		workspace.id = id;
		workspace.name = name;
		workspace.ownerUserId = ownerUserId;
		workspace.createdAt = now;
		workspace.updatedAt = now;
		return workspace;
	}

	public UUID getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public UUID getOwnerUserId() {
		return ownerUserId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}

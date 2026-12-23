package com.fieldsync.workspace.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "workspace_members")
@IdClass(WorkspaceMemberId.class)
public class WorkspaceMember {

	@Id
	@Column(name = "workspace_id")
	private UUID workspaceId;

	@Id
	@Column(name = "user_id")
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private WorkspaceRole role;

	@Column(name = "joined_at", nullable = false, updatable = false)
	private Instant joinedAt;

	protected WorkspaceMember() {
	}

	public static WorkspaceMember owner(UUID workspaceId, UUID userId, Instant now) {
		return create(workspaceId, userId, WorkspaceRole.OWNER, now);
	}

	public static WorkspaceMember member(UUID workspaceId, UUID userId, Instant now) {
		return create(workspaceId, userId, WorkspaceRole.MEMBER, now);
	}

	private static WorkspaceMember create(UUID workspaceId, UUID userId, WorkspaceRole role, Instant now) {
		WorkspaceMember member = new WorkspaceMember();
		member.workspaceId = workspaceId;
		member.userId = userId;
		member.role = role;
		member.joinedAt = now;
		return member;
	}

	public boolean isOwner() {
		return role == WorkspaceRole.OWNER;
	}

	public UUID getWorkspaceId() {
		return workspaceId;
	}

	public UUID getUserId() {
		return userId;
	}

	public WorkspaceRole getRole() {
		return role;
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

}

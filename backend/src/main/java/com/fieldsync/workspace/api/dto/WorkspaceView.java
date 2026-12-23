package com.fieldsync.workspace.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.fieldsync.workspace.domain.Workspace;
import com.fieldsync.workspace.domain.WorkspaceRole;

public record WorkspaceView(UUID id, String name, UUID ownerUserId, String role, Instant createdAt,
		Instant updatedAt) {

	public static WorkspaceView from(Workspace workspace, WorkspaceRole role) {
		return new WorkspaceView(workspace.getId(), workspace.getName(), workspace.getOwnerUserId(), role.name(),
				workspace.getCreatedAt(), workspace.getUpdatedAt());
	}

}

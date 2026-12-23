package com.fieldsync.workspace.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Composite primary key for workspace membership: (workspace_id, user_id).
 */
public class WorkspaceMemberId implements Serializable {

	private UUID workspaceId;

	private UUID userId;

	public WorkspaceMemberId() {
	}

	public WorkspaceMemberId(UUID workspaceId, UUID userId) {
		this.workspaceId = workspaceId;
		this.userId = userId;
	}

	public UUID getWorkspaceId() {
		return workspaceId;
	}

	public UUID getUserId() {
		return userId;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof WorkspaceMemberId that)) {
			return false;
		}
		return Objects.equals(workspaceId, that.workspaceId) && Objects.equals(userId, that.userId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(workspaceId, userId);
	}

}

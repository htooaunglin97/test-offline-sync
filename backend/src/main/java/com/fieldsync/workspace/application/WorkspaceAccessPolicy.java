package com.fieldsync.workspace.application;

import java.util.UUID;

import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import com.fieldsync.workspace.domain.WorkspaceMember;
import com.fieldsync.workspace.infrastructure.WorkspaceMemberRepository;
import org.springframework.stereotype.Component;

/**
 * Single place where workspace membership and role rules are enforced.
 * Non-members receive the same response whether or not the workspace exists, so workspace ids
 * cannot be probed.
 */
@Component
public class WorkspaceAccessPolicy {

	private final WorkspaceMemberRepository members;

	public WorkspaceAccessPolicy(WorkspaceMemberRepository members) {
		this.members = members;
	}

	public WorkspaceMember requireMember(UUID workspaceId, UUID userId) {
		return members.findByWorkspaceIdAndUserId(workspaceId, userId)
			.orElseThrow(() -> new ApiException(ErrorCode.WORKSPACE_ACCESS_DENIED,
					"You do not have access to this workspace."));
	}

	public WorkspaceMember requireOwner(UUID workspaceId, UUID userId) {
		WorkspaceMember member = requireMember(workspaceId, userId);
		if (!member.isOwner()) {
			throw new ApiException(ErrorCode.WORKSPACE_OWNER_REQUIRED,
					"Only the workspace owner can perform this action.");
		}
		return member;
	}

}

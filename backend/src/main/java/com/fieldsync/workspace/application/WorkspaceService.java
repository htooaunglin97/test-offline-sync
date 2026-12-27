package com.fieldsync.workspace.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fieldsync.auth.domain.User;
import com.fieldsync.auth.infrastructure.UserRepository;
import com.fieldsync.common.audit.AuditService;
import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import com.fieldsync.sync.domain.SyncStream;
import com.fieldsync.sync.infrastructure.SyncStreamRepository;
import com.fieldsync.workspace.api.dto.MemberView;
import com.fieldsync.workspace.api.dto.WorkspaceView;
import com.fieldsync.workspace.domain.Workspace;
import com.fieldsync.workspace.domain.WorkspaceMember;
import com.fieldsync.workspace.domain.WorkspaceRole;
import com.fieldsync.workspace.infrastructure.WorkspaceMemberRepository;
import com.fieldsync.workspace.infrastructure.WorkspaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceService {

	private final WorkspaceRepository workspaces;

	private final WorkspaceMemberRepository members;

	private final UserRepository users;

	private final SyncStreamRepository syncStreams;

	private final WorkspaceAccessPolicy accessPolicy;

	private final AuditService audit;

	private final Clock clock;

	public WorkspaceService(WorkspaceRepository workspaces, WorkspaceMemberRepository members, UserRepository users,
			SyncStreamRepository syncStreams, WorkspaceAccessPolicy accessPolicy, AuditService audit, Clock clock) {
		this.workspaces = workspaces;
		this.members = members;
		this.users = users;
		this.syncStreams = syncStreams;
		this.accessPolicy = accessPolicy;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public WorkspaceView createWorkspace(UUID actorUserId, UUID actorDeviceId, String name) {
		Instant now = clock.instant();
		String trimmedName = name.trim();
		Workspace workspace = Workspace.create(UUID.randomUUID(), trimmedName, actorUserId, now);
		workspaces.save(workspace);
		members.save(WorkspaceMember.owner(workspace.getId(), actorUserId, now));
		syncStreams.save(SyncStream.initial(workspace.getId(), now));
		audit.record(workspace.getId(), actorUserId, actorDeviceId, "WORKSPACE_CREATED", "WORKSPACE",
				workspace.getId(), Map.of("name", trimmedName));
		return WorkspaceView.from(workspace, WorkspaceRole.OWNER);
	}

	@Transactional(readOnly = true)
	public List<WorkspaceView> listWorkspaces(UUID userId) {
		List<WorkspaceMember> memberships = members.findByUserId(userId);
		if (memberships.isEmpty()) {
			return List.of();
		}
		Map<UUID, Workspace> byId = workspaces.findAllById(memberships.stream().map(WorkspaceMember::getWorkspaceId).toList())
			.stream()
			.collect(Collectors.toMap(Workspace::getId, Function.identity()));
		return memberships.stream()
			.map(member -> {
				Workspace workspace = byId.get(member.getWorkspaceId());
				return (workspace == null) ? null : WorkspaceView.from(workspace, member.getRole());
			})
			.filter(Objects::nonNull)
			.sorted(Comparator.comparing(WorkspaceView::name, String.CASE_INSENSITIVE_ORDER))
			.toList();
	}

	@Transactional(readOnly = true)
	public WorkspaceView getWorkspace(UUID workspaceId, UUID userId) {
		WorkspaceMember member = accessPolicy.requireMember(workspaceId, userId);
		Workspace workspace = workspaces.findById(workspaceId)
			.orElseThrow(() -> new ApiException(ErrorCode.WORKSPACE_ACCESS_DENIED,
					"You do not have access to this workspace."));
		return WorkspaceView.from(workspace, member.getRole());
	}

	@Transactional(readOnly = true)
	public List<MemberView> listMembers(UUID workspaceId, UUID actorUserId) {
		accessPolicy.requireMember(workspaceId, actorUserId);
		List<WorkspaceMember> workspaceMembers = members.findByWorkspaceIdOrderByJoinedAtAsc(workspaceId);
		Map<UUID, User> usersById = users
			.findAllById(workspaceMembers.stream().map(WorkspaceMember::getUserId).toList())
			.stream()
			.collect(Collectors.toMap(User::getId, Function.identity()));
		return workspaceMembers.stream()
			.map(member -> {
				User user = usersById.get(member.getUserId());
				if (user == null) {
					return null;
				}
				return new MemberView(user.getId(), user.getEmail(), user.getDisplayName(), member.getRole().name(),
						member.getJoinedAt());
			})
			.filter(Objects::nonNull)
			.toList();
	}
	
	public MemberView addMember(UUID workspaceId, UUID actorUserId, UUID actorDeviceId, String email) {
		accessPolicy.requireOwner(workspaceId, actorUserId);
		String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
		User target = users.findByEmailIgnoreCase(normalizedEmail)
			.filter(User::isActive)
			.orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND,
					"No active user exists with that email address."));
		if (members.existsByWorkspaceIdAndUserId(workspaceId, target.getId())) {
			throw new ApiException(ErrorCode.MEMBER_ALREADY_EXISTS,
					"That user is already a member of this workspace.");
		}
		Instant now = clock.instant();
		WorkspaceMember member = WorkspaceMember.member(workspaceId, target.getId(), now);
		members.save(member);
		audit.record(workspaceId, actorUserId, actorDeviceId, "MEMBER_ADDED", "USER", target.getId(),
				Map.of("role", WorkspaceRole.MEMBER.name()));
		return new MemberView(target.getId(), target.getEmail(), target.getDisplayName(), member.getRole().name(),
				member.getJoinedAt());
	}

	@Transactional
	public void removeMember(UUID workspaceId, UUID actorUserId, UUID actorDeviceId, UUID targetUserId) {
		accessPolicy.requireOwner(workspaceId, actorUserId);
		Workspace workspace = workspaces.findById(workspaceId)
			.orElseThrow(() -> new ApiException(ErrorCode.WORKSPACE_ACCESS_DENIED,
					"You do not have access to this workspace."));
		if (targetUserId.equals(workspace.getOwnerUserId())) {
			throw new ApiException(ErrorCode.CANNOT_REMOVE_OWNER, "The workspace owner cannot be removed.");
		}
		WorkspaceMember member = members.findByWorkspaceIdAndUserId(workspaceId, targetUserId)
			.orElseThrow(() -> new ApiException(ErrorCode.MEMBER_NOT_FOUND,
					"That user is not a member of this workspace."));
		if (member.isOwner()) {
			throw new ApiException(ErrorCode.CANNOT_REMOVE_OWNER, "The workspace owner cannot be removed.");
		}
		members.delete(member);
		audit.record(workspaceId, actorUserId, actorDeviceId, "MEMBER_REMOVED", "USER", targetUserId, Map.of());
	}

}

package com.fieldsync.workspace.api;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import com.fieldsync.workspace.api.dto.AddMemberRequest;
import com.fieldsync.workspace.api.dto.CreateWorkspaceRequest;
import com.fieldsync.workspace.api.dto.MemberView;
import com.fieldsync.workspace.api.dto.WorkspaceView;
import com.fieldsync.workspace.application.WorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Workspace and membership endpoints. Every operation is scoped by the authenticated user's
 * membership; owner-only operations are checked by the application service using the workspace
 * id from the path, never from the request body.
 */
@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

	private final WorkspaceService workspaceService;

	public WorkspaceController(WorkspaceService workspaceService) {
		this.workspaceService = workspaceService;
	}

	@GetMapping
	public List<WorkspaceView> list(@AuthenticationPrincipal Jwt jwt) {
		return workspaceService.listWorkspaces(userId(jwt));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public WorkspaceView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateWorkspaceRequest request) {
		return workspaceService.createWorkspace(userId(jwt), deviceId(jwt), request.name());
	}

	@GetMapping("/{workspaceId}")
	public WorkspaceView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
		return workspaceService.getWorkspace(workspaceId, userId(jwt));
	}

	@GetMapping("/{workspaceId}/members")
	public List<MemberView> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId) {
		return workspaceService.listMembers(workspaceId, userId(jwt));
	}

	@PostMapping("/{workspaceId}/members")
	@ResponseStatus(HttpStatus.CREATED)
	public MemberView addMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
			@Valid @RequestBody AddMemberRequest request) {
		return workspaceService.addMember(workspaceId, userId(jwt), deviceId(jwt), request.email());
	}

	@DeleteMapping("/{workspaceId}/members/{userId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID workspaceId,
			@PathVariable("userId") UUID targetUserId) {
		workspaceService.removeMember(workspaceId, userId(jwt), deviceId(jwt), targetUserId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	private static UUID deviceId(Jwt jwt) {
		String deviceId = jwt.getClaimAsString("did");
		return (deviceId == null) ? null : UUID.fromString(deviceId);
	}

}

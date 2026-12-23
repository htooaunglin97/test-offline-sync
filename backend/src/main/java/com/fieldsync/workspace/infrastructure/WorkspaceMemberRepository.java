package com.fieldsync.workspace.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fieldsync.workspace.domain.WorkspaceMember;
import com.fieldsync.workspace.domain.WorkspaceMemberId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, WorkspaceMemberId> {

	Optional<WorkspaceMember> findByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);

	List<WorkspaceMember> findByWorkspaceIdOrderByJoinedAtAsc(UUID workspaceId);

	List<WorkspaceMember> findByUserId(UUID userId);

	boolean existsByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);

}

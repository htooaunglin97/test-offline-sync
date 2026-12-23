package com.fieldsync.common.audit;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

	List<AuditEvent> findByActorUserIdOrderByCreatedAtDesc(UUID actorUserId);

	List<AuditEvent> findByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

}

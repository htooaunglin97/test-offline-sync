package com.fieldsync.common.audit;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes audit events in an independent transaction so security-relevant outcomes
 * (failed logins, refresh-token reuse, or actions whose business transaction later rolls back)
 * are still recorded. Successful business operations commit separately from their audit rows.
 */
@Service
public class AuditService {

	private final AuditEventRepository repository;
	private final Clock clock;

	public AuditService(AuditEventRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(UUID workspaceId, UUID actorUserId, UUID deviceId, String action, String entityType,
			UUID entityId, Map<String, Object> metadata) {
		repository.save(AuditEvent.record(workspaceId, actorUserId, deviceId, action, entityType, entityId, metadata,
				clock.instant()));
	}

}

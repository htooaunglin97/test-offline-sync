package com.fieldsync.sync.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Per-workspace sequence allocator and lock target for sync mutations.
 *
 * <p>Sync writes lock this row before allocating the next change sequence number, so the
 * workspace's {@code seq} order equals commit order. The row is created with its workspace.
 */
@Entity
@Table(name = "sync_streams")
public class SyncStream {

	@Id
	@Column(name = "workspace_id")
	private UUID workspaceId;

	@Column(name = "last_change_seq", nullable = false)
	private long lastChangeSeq;

	@Column(name = "min_available_seq", nullable = false)
	private long minAvailableSeq;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected SyncStream() {
	}

	public static SyncStream initial(UUID workspaceId, Instant now) {
		SyncStream stream = new SyncStream();
		stream.workspaceId = workspaceId;
		stream.lastChangeSeq = 0;
		stream.minAvailableSeq = 0;
		stream.updatedAt = now;
		return stream;
	}

	public UUID getWorkspaceId() {
		return workspaceId;
	}

	public long getLastChangeSeq() {
		return lastChangeSeq;
	}

	public long getMinAvailableSeq() {
		return minAvailableSeq;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}

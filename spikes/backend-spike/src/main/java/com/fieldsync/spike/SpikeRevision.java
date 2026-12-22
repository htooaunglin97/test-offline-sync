package com.fieldsync.spike;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Throwaway spike entity: maps a jsonb column to Map&lt;String, Object&gt; through Hibernate 7.4
 * on Jackson 3, to verify immutable revision snapshots can be stored and queried.
 */
@Entity
@Table(name = "spike_revisions")
public class SpikeRevision {

    @Id
    private UUID id;

    @Column(name = "record_id", nullable = false)
    private UUID recordId;

    @Column(nullable = false)
    private long version;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> data;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SpikeRevision() {
    }

    public SpikeRevision(UUID id, UUID recordId, long version, Map<String, Object> data) {
        this.id = id;
        this.recordId = recordId;
        this.version = version;
        this.data = data;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getRecordId() {
        return recordId;
    }

    public long getVersion() {
        return version;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

package com.fieldsync.spike;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * Throwaway spike entity: proves a typed JPA entity validated against a Flyway-managed table
 * and a Hibernate-managed optimistic-lock version.
 */
@Entity
@Table(name = "spike_records")
public class SpikeRecord {

    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SpikeRecord() {
    }

    public SpikeRecord(UUID id, String title) {
        this.id = id;
        this.title = title;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void rename(String newTitle) {
        this.title = newTitle;
    }
}

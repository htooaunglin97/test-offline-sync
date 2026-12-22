package com.fieldsync.spike;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SpikeRevisionRepository extends JpaRepository<SpikeRevision, UUID> {
}

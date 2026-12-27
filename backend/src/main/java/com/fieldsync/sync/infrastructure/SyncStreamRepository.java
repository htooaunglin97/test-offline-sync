package com.fieldsync.sync.infrastructure;

import java.util.UUID;

import com.fieldsync.sync.domain.SyncStream;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncStreamRepository extends JpaRepository<SyncStream, UUID> {

}

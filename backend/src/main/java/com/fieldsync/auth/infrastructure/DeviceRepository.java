package com.fieldsync.auth.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fieldsync.auth.domain.Device;
import com.fieldsync.auth.domain.DeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

	Optional<Device> findByUserIdAndInstallIdAndStatus(UUID userId, UUID installId, DeviceStatus status);

	Optional<Device> findByIdAndUserId(UUID id, UUID userId);

	List<Device> findByUserIdOrderByCreatedAtDesc(UUID userId);

}

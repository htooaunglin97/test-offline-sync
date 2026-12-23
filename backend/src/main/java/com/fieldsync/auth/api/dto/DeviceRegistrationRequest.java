package com.fieldsync.auth.api.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DeviceRegistrationRequest(
		@NotNull UUID installId,
		@Size(max = 100) String name,
		@Size(max = 40) String platform,
		@Size(max = 30) String appVersion) {
}

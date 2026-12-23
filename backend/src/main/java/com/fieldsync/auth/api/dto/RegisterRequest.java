package com.fieldsync.auth.api.dto;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank @Email @Size(max = 320) String email,
		@NotBlank @Size(min = 12, max = 128) String password,
		@NotBlank @Size(max = 100) String displayName,
		@NotNull UUID installId,
		@Size(max = 100) String deviceName,
		@Size(max = 40) String platform,
		@Size(max = 30) String appVersion) {
}

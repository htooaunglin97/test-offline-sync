package com.fieldsync.workspace.api.dto;

import java.time.Instant;
import java.util.UUID;

public record MemberView(UUID userId, String email, String displayName, String role, Instant joinedAt) {
}

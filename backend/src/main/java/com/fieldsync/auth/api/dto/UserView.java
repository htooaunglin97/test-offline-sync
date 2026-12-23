package com.fieldsync.auth.api.dto;

import java.util.UUID;

import com.fieldsync.auth.domain.User;

public record UserView(UUID id, String email, String displayName) {

	public static UserView from(User user) {
		return new UserView(user.getId(), user.getEmail(), user.getDisplayName());
	}

}

package com.fieldsync.auth.api.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresInSeconds, UserView user,
		DeviceView device) {

	public static AuthResponse bearer(String accessToken, long expiresInSeconds, UserView user, DeviceView device) {
		return new AuthResponse(accessToken, "Bearer", expiresInSeconds, user, device);
	}

}

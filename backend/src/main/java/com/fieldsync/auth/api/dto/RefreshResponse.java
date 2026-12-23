package com.fieldsync.auth.api.dto;

public record RefreshResponse(String accessToken, String tokenType, long expiresInSeconds) {

	public static RefreshResponse bearer(String accessToken, long expiresInSeconds) {
		return new RefreshResponse(accessToken, "Bearer", expiresInSeconds);
	}

}

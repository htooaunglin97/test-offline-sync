package com.fieldsync.common.error;

import org.springframework.http.HttpStatus;

/**
 * Stable machine-readable error codes returned in RFC 9457 problem responses.
 * Codes are part of the API contract; add new values as endpoints are introduced.
 */
public enum ErrorCode {

	BAD_REQUEST(HttpStatus.BAD_REQUEST, "Bad request"),
	VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
	RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
	NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Not acceptable"),
	UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error"),
	REQUEST_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "Request failed");

	private final HttpStatus status;
	private final String title;

	ErrorCode(HttpStatus status, String title) {
		this.status = status;
		this.title = title;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getTitle() {
		return title;
	}

	/**
	 * Maps a generic HTTP error raised by the framework to the closest stable code.
	 */
	public static ErrorCode forStatus(HttpStatus status) {
		return switch (status.value()) {
			case 400 -> BAD_REQUEST;
			case 404 -> RESOURCE_NOT_FOUND;
			case 405 -> METHOD_NOT_ALLOWED;
			case 406 -> NOT_ACCEPTABLE;
			case 415 -> UNSUPPORTED_MEDIA_TYPE;
			default -> status.is5xxServerError() ? INTERNAL_ERROR : REQUEST_FAILED;
		};
	}

}

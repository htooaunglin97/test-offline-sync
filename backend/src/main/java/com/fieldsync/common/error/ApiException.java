package com.fieldsync.common.error;

/**
 * Application-level exception carrying a stable {@link ErrorCode}. Thrown by
 * controllers and services when a request should fail with a specific problem response.
 */
public class ApiException extends RuntimeException {

	private final ErrorCode code;

	public ApiException(ErrorCode code, String detail) {
		super(detail);
		this.code = code;
	}

	public ApiException(ErrorCode code, String detail, Throwable cause) {
		super(detail, cause);
		this.code = code;
	}

	public ErrorCode getCode() {
		return code;
	}

}

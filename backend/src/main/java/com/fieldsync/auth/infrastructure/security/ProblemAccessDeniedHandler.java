package com.fieldsync.auth.infrastructure.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.fieldsync.common.error.ErrorCode;

/**
 * Returns a ProblemDetail response for authenticated requests that are not allowed to proceed,
 * including requests rejected by CSRF protection.
 */
@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

	private final ProblemResponseWriter writer;

	public ProblemAccessDeniedHandler(ProblemResponseWriter writer) {
		this.writer = writer;
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException {
		writer.write(request, response, HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
				"You do not have permission to perform this action.");
	}

}

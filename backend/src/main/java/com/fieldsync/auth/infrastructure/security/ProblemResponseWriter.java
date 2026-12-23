package com.fieldsync.auth.infrastructure.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import com.fieldsync.common.error.ErrorCode;

/**
 * Writes RFC 9457 problem responses from the security filter chain, before a request reaches
 * Spring MVC's exception handler. The body shape matches {@code ApiExceptionHandler}.
 */
@Component
public class ProblemResponseWriter {

	private final JsonMapper jsonMapper;
	private final Clock clock;

	public ProblemResponseWriter(JsonMapper jsonMapper, Clock clock) {
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, ErrorCode code,
			String detail) throws IOException {
		if (response.isCommitted()) {
			return;
		}
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", "about:blank");
		body.put("title", code.getTitle());
		body.put("status", status.value());
		body.put("detail", detail);
		body.put("instance", request.getRequestURI());
		body.put("code", code.name());
		body.put("timestamp", clock.instant());

		try {
			jsonMapper.writeValue(response.getOutputStream(), body);
		}
		catch (Exception ex) {
			throw new IOException("Failed to write security problem response", ex);
		}
	}

}

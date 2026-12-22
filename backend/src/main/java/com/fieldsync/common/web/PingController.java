package com.fieldsync.common.web;

import java.time.Clock;
import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight service identity endpoint used by clients and operators to check
 * that the API is reachable. Deeper health information lives under /actuator/health.
 */
@RestController
@RequestMapping("/api/v1")
public class PingController {

	static final String SERVICE_NAME = "fieldsync-backend";

	private final Clock clock;

	public PingController(Clock clock) {
		this.clock = clock;
	}

	@GetMapping("/ping")
	public PingResponse ping() {
		return new PingResponse("ok", SERVICE_NAME, Instant.now(clock));
	}

	public record PingResponse(String status, String service, Instant time) {
	}

}

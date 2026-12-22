package com.fieldsync.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the application clock as an injected dependency so time-dependent
 * behaviour (timestamps, token expiry, retry schedules) can be controlled in tests.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}

}

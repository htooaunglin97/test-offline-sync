package com.fieldsync.auth.api;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.fieldsync.auth.infrastructure.security.JwtProperties;
import com.fieldsync.auth.infrastructure.security.RefreshCookieProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Reads and writes the refresh-session cookie. The cookie is HttpOnly, SameSite=Lax, scoped to
 * the auth endpoints, and marked Secure when configured for HTTPS deployments.
 */
@Component
public class RefreshCookieService {

	private static final String COOKIE_PATH = "/api/v1/auth";

	private static final String SAME_SITE = "Lax";

	private final RefreshCookieProperties properties;

	private final JwtProperties jwtProperties;

	public RefreshCookieService(RefreshCookieProperties properties, JwtProperties jwtProperties) {
		this.properties = properties;
		this.jwtProperties = jwtProperties;
	}

	public void write(HttpServletResponse response, String rawRefreshToken) {
		response.addHeader(HttpHeaders.SET_COOKIE,
				buildCookie(rawRefreshToken, jwtProperties.getRefreshTokenTtl()).toString());
	}

	public void clear(HttpServletResponse response) {
		response.addHeader(HttpHeaders.SET_COOKIE, buildCookie("", Duration.ZERO).toString());
	}

	public Optional<String> read(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return Optional.empty();
		}
		return Arrays.stream(cookies)
			.filter(cookie -> properties.getName().equals(cookie.getName()))
			.map(Cookie::getValue)
			.filter(value -> value != null && !value.isBlank())
			.findFirst();
	}

	private ResponseCookie buildCookie(String value, Duration maxAge) {
		return ResponseCookie.from(properties.getName(), value)
			.httpOnly(true)
			.secure(properties.isSecure())
			.sameSite(SAME_SITE)
			.path(COOKIE_PATH)
			.maxAge(maxAge)
			.build();
	}

}

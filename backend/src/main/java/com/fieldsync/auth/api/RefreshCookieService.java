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
 * Reads and writes the authentication cookies.
 *
 * <ul>
 *   <li>{@code fieldsync_refresh}: HttpOnly, SameSite=Lax, scoped to the auth endpoints, marked
 *       Secure when configured for HTTPS deployments.</li>
 *   <li>{@code fieldsync_session}: a readable, non-secret hint that a refresh session may exist.
 *       The SPA uses it to avoid probing {@code /auth/refresh} when signed out and to know that it
 *       should bootstrap CSRF before restoring a session in a new browser session.</li>
 * </ul>
 */
@Component
public class RefreshCookieService {

	public static final String SESSION_HINT_COOKIE = "fieldsync_session";

	private static final String COOKIE_PATH = "/api/v1/auth";

	private static final String SESSION_HINT_PATH = "/";

	private static final String SAME_SITE = "Lax";

	private final RefreshCookieProperties properties;

	private final JwtProperties jwtProperties;

	public RefreshCookieService(RefreshCookieProperties properties, JwtProperties jwtProperties) {
		this.properties = properties;
		this.jwtProperties = jwtProperties;
	}

	public void write(HttpServletResponse response, String rawRefreshToken) {
		Duration maxAge = jwtProperties.getRefreshTokenTtl();
		response.addHeader(HttpHeaders.SET_COOKIE,
				buildCookie(properties.getName(), rawRefreshToken, COOKIE_PATH, maxAge, true).toString());
		response.addHeader(HttpHeaders.SET_COOKIE,
				buildCookie(SESSION_HINT_COOKIE, "1", SESSION_HINT_PATH, maxAge, false).toString());
	}

	public void clear(HttpServletResponse response) {
		response.addHeader(HttpHeaders.SET_COOKIE,
				buildCookie(properties.getName(), "", COOKIE_PATH, Duration.ZERO, true).toString());
		response.addHeader(HttpHeaders.SET_COOKIE,
				buildCookie(SESSION_HINT_COOKIE, "", SESSION_HINT_PATH, Duration.ZERO, false).toString());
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

	private ResponseCookie buildCookie(String name, String value, String path, Duration maxAge, boolean httpOnly) {
		return ResponseCookie.from(name, value)
			.httpOnly(httpOnly)
			.secure(properties.isSecure())
			.sameSite(SAME_SITE)
			.path(path)
			.maxAge(maxAge)
			.build();
	}

}

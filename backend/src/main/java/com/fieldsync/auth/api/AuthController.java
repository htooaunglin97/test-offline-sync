package com.fieldsync.auth.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import com.fieldsync.auth.api.dto.AuthResponse;
import com.fieldsync.auth.api.dto.DeviceView;
import com.fieldsync.auth.api.dto.LoginRequest;
import com.fieldsync.auth.api.dto.RefreshResponse;
import com.fieldsync.auth.api.dto.RegisterRequest;
import com.fieldsync.auth.api.dto.UserView;
import com.fieldsync.auth.application.AuthService;
import com.fieldsync.auth.application.AuthService.AuthSession;
import com.fieldsync.auth.application.AuthService.RefreshedSession;
import com.fieldsync.common.error.ApiException;
import com.fieldsync.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Account and session endpoints. Access tokens are returned in JSON and held in memory by the
 * client; refresh tokens are delivered only as an HttpOnly cookie. Register, login, refresh, and
 * logout are the only endpoints that do not require a bearer access token, and only refresh and
 * logout require a CSRF token.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	private final RefreshCookieService refreshCookies;

	public AuthController(AuthService authService, RefreshCookieService refreshCookies) {
		this.authService = authService;
		this.refreshCookies = refreshCookies;
	}

	/**
	 * Bootstraps the readable {@code XSRF-TOKEN} cookie for the SPA. The CSRF cookie is a session
	 * cookie, so the client calls this before a CSRF-protected refresh when starting a new browser
	 * session. {@code CsrfCookieFilter} writes the cookie on every response, including this one.
	 */
	@GetMapping("/csrf")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void csrf() {
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response) {
		AuthSession session = authService.register(request);
		refreshCookies.write(response, session.rawRefreshToken());
		return toResponse(session);
	}

	@PostMapping("/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
		AuthSession session = authService.login(request);
		refreshCookies.write(response, session.rawRefreshToken());
		return toResponse(session);
	}

	@PostMapping("/refresh")
	public RefreshResponse refresh(HttpServletRequest request, HttpServletResponse response) {
		String rawToken = refreshCookies.read(request)
			.orElseThrow(() -> new ApiException(ErrorCode.AUTH_REFRESH_INVALID,
					"No refresh session was provided."));
		try {
			RefreshedSession session = authService.refresh(rawToken);
			refreshCookies.write(response, session.rawRefreshToken());
			return RefreshResponse.bearer(session.accessToken(), session.expiresInSeconds());
		}
		catch (ApiException ex) {
			// The presented cookie is no longer usable; drop it so the browser stops sending it.
			refreshCookies.clear(response);
			throw ex;
		}
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest request, HttpServletResponse response) {
		refreshCookies.read(request).ifPresent(authService::logout);
		refreshCookies.clear(response);
	}

	private static AuthResponse toResponse(AuthSession session) {
		return AuthResponse.bearer(session.accessToken(), session.expiresInSeconds(), UserView.from(session.user()),
				DeviceView.from(session.device()));
	}

}

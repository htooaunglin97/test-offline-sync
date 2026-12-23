package com.fieldsync.auth.infrastructure.security;

import java.io.IOException;
import java.util.Collection;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves the deferred CSRF token on every request and guarantees that the readable
 * {@code XSRF-TOKEN} cookie is present in the response. Angular needs that cookie before it can
 * send the matching {@code X-XSRF-TOKEN} header on refresh and logout requests.
 */
final class CsrfCookieFilter extends OncePerRequestFilter {

	static final String CSRF_COOKIE_NAME = "XSRF-TOKEN";

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
		if (csrfToken != null) {
			String tokenValue = csrfToken.getToken();
			if (!csrfCookieAlreadyWritten(response)) {
				ResponseCookie cookie = ResponseCookie.from(CSRF_COOKIE_NAME, tokenValue)
					.httpOnly(false)
					.secure(request.isSecure())
					.sameSite("Lax")
					.path("/")
					.build();
				response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
			}
		}
		chain.doFilter(request, response);
	}

	private static boolean csrfCookieAlreadyWritten(HttpServletResponse response) {
		Collection<String> setCookies = response.getHeaders(HttpHeaders.SET_COOKIE);
		return setCookies.stream().anyMatch(header -> header.startsWith(CSRF_COOKIE_NAME + "="));
	}

}

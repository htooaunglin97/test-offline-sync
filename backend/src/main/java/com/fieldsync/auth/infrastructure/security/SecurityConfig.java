package com.fieldsync.auth.infrastructure.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Stateless JWT resource server with cookie-based refresh sessions.
 *
 * <p>Only the two cookie-authenticated endpoints ({@code POST /api/v1/auth/refresh} and
 * {@code POST /api/v1/auth/logout}) require a CSRF token. Bearer-token endpoints do not use
 * ambient cookie credentials and are therefore not CSRF targets. The CSRF token is exposed in
 * the readable {@code XSRF-TOKEN} cookie and must be echoed in {@code X-XSRF-TOKEN}; Angular's
 * HttpClient does this automatically for same-origin requests.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

	static final String REFRESH_PATH = "/api/v1/auth/refresh";

	static final String LOGOUT_PATH = "/api/v1/auth/logout";

	@Bean
	public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
			ProblemAuthenticationEntryPoint authenticationEntryPoint,
			ProblemAccessDeniedHandler accessDeniedHandler) throws Exception {

		CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
		// Load the CSRF token eagerly on every request so the XSRF-TOKEN cookie is issued to the SPA.
		csrfRequestHandler.setCsrfRequestAttributeName(null);

		http
			.csrf(csrf -> csrf
				.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
				.csrfTokenRequestHandler(csrfRequestHandler)
				.ignoringRequestMatchers(SecurityConfig::isNotCookieSessionEndpoint))
			.cors(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/v1/auth/register", "/api/v1/auth/login", REFRESH_PATH, LOGOUT_PATH,
						"/api/v1/auth/csrf")
					.permitAll()
				.requestMatchers("/actuator/health", "/actuator/info")
					.permitAll()
				.requestMatchers("/error")
					.permitAll()
				.anyRequest()
					.authenticated())
			.oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults())
				.authenticationEntryPoint(authenticationEntryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.exceptionHandling(ex -> ex
				.authenticationEntryPoint(authenticationEntryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);

		return http.build();
	}

	/**
	 * CSRF is ignored everywhere except the two cookie-session POST endpoints.
	 */
	private static boolean isNotCookieSessionEndpoint(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		boolean cookieSessionEndpoint = REFRESH_PATH.equals(path) || LOGOUT_PATH.equals(path);
		return !(cookieSessionEndpoint && HttpMethod.POST.matches(request.getMethod()));
	}

}

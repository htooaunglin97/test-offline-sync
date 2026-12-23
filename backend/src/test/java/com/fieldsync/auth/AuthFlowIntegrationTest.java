package com.fieldsync.auth;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import com.fieldsync.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery-staple";

	private static final String REFRESH_COOKIE = "fieldsync_refresh";

	private static final String XSRF_COOKIE = "XSRF-TOKEN";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void csrfEndpointBootstrapsReadableTokenWithoutAuthentication() throws Exception {
		MvcResult result = mockMvc.perform(get("/api/v1/auth/csrf"))
			.andExpect(status().isNoContent())
			.andReturn();

		assertThat(setCookieHeader(result, XSRF_COOKIE)).doesNotContain("HttpOnly");
	}

	// ---------------------------------------------------------------- registration

	@Test
	void registerCreatesAccountDevicePersonalWorkspaceAndSession() throws Exception {
		String email = uniqueEmail("Alice");
		UUID installId = UUID.randomUUID();

		MvcResult result = mockMvc
			.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(json(registerPayload(email, "Alice", installId))))
			.andExpect(status().isCreated())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
			.andExpect(jsonPath("$.expiresInSeconds").value(900))
			.andExpect(jsonPath("$.user.email").value(email.toLowerCase()))
			.andExpect(jsonPath("$.user.displayName").value("Alice"))
			.andExpect(jsonPath("$.device.id", not(emptyOrNullString())))
			.andExpect(jsonPath("$.device.status").value("ACTIVE"))
			.andReturn();

		// Refresh cookie flags and CSRF cookie issuance.
		String refreshSetCookie = setCookieHeader(result, REFRESH_COOKIE);
		assertThat(refreshSetCookie).contains("HttpOnly", "SameSite=Lax", "Path=/api/v1/auth", "Max-Age=2592000")
			.doesNotContain("Secure");
		String xsrfSetCookie = setCookieHeader(result, XSRF_COOKIE);
		assertThat(xsrfSetCookie).doesNotContain("HttpOnly");
		String sessionHintSetCookie = setCookieHeader(result, "fieldsync_session");
		assertThat(sessionHintSetCookie).contains("Path=/", "Max-Age=2592000", "SameSite=Lax")
			.doesNotContain("HttpOnly");

		String accessToken = accessToken(result);
		UUID userId = userId(result);

		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email.toLowerCase()))
			.andExpect(jsonPath("$.displayName").value("Alice"));

		mockMvc.perform(get("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].name").value("Alice's workspace"))
			.andExpect(jsonPath("$[0].role").value("OWNER"))
			.andExpect(jsonPath("$[0].ownerUserId").value(userId.toString()));

		mockMvc.perform(get("/api/v1/devices").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].status").value("ACTIVE"));

		String passwordHash = jdbc.queryForObject("select password_hash from users where id = ?", String.class,
				userId);
		assertThat(passwordHash).startsWith("$argon2id$").doesNotContain(PASSWORD);

		Integer auditEvents = jdbc.queryForObject("""
				select count(*) from audit_events
				where actor_user_id = ? and action in ('USER_REGISTERED', 'WORKSPACE_CREATED', 'DEVICE_REGISTERED')
				""", Integer.class, userId);
		assertThat(auditEvents).isEqualTo(3);
	}

	@Test
	void registerRejectsDuplicateEmailIgnoringCase() throws Exception {
		String email = uniqueEmail("Duplicate");
		UUID installId = UUID.randomUUID();

		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content(json(registerPayload(email, "First", installId)))).andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content(json(registerPayload(email.toUpperCase(), "Second", UUID.randomUUID()))))
			.andExpect(status().isConflict())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
	}

	@Test
	void registerValidatesRequestFields() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"not-an-email\",\"password\":\"short\",\"displayName\":\"\",\"installId\":null}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors", hasSize(4)))
			.andReturn();

		List<String> fields = JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
		assertThat(fields).containsExactlyInAnyOrder("email", "password", "displayName", "installId");
	}

	// ---------------------------------------------------------------- login

	@Test
	void loginIssuesSessionForDeviceAndAuditsAttempts() throws Exception {
		String email = uniqueEmail("Bob");
		UUID installA = UUID.randomUUID();
		UUID installB = UUID.randomUUID();
		MvcResult registered = register(email, "Bob", installA);
		UUID deviceA = deviceId(registered);

		// Logging in from the same browser installation reuses the active device.
		MvcResult sameInstall = login(email.toUpperCase(), PASSWORD, installA).andExpect(status().isOk())
			.andReturn();
		assertThat(deviceId(sameInstall)).isEqualTo(deviceA);

		// A second installation becomes a separate active device.
		MvcResult secondDevice = login(email, PASSWORD, installB).andExpect(status().isOk()).andReturn();
		UUID deviceB = deviceId(secondDevice);
		assertThat(deviceB).isNotEqualTo(deviceA);
		String tokenB = accessToken(secondDevice);

		mockMvc.perform(get("/api/v1/devices").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)));

		// Wrong password and unknown email are indistinguishable.
		login(email, "wrong-password-value", installB).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"))
			.andExpect(jsonPath("$.detail").value("Invalid email or password."));
		login(uniqueEmail("ghost"), PASSWORD, installB).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_CREDENTIALS"));

		UUID userId = userId(registered);
		Integer failed = jdbc.queryForObject(
				"select count(*) from audit_events where action = 'LOGIN_FAILED' and metadata->>'reason' = 'INVALID_CREDENTIALS' and (actor_user_id = ? or actor_user_id is null)",
				Integer.class, userId);
		Integer succeeded = jdbc.queryForObject(
				"select count(*) from audit_events where action = 'LOGIN_SUCCEEDED' and actor_user_id = ?",
				Integer.class, userId);
		assertThat(failed).isGreaterThanOrEqualTo(2);
		assertThat(succeeded).isEqualTo(2);
	}

	// ---------------------------------------------------------------- refresh rotation and CSRF

	@Test
	void refreshRotatesTokenAndReuseRevokesTheFamily() throws Exception {
		String email = uniqueEmail("Refresh");
		MvcResult registered = register(email, "Refresh", UUID.randomUUID());
		Cookie refresh1 = refreshCookie(registered);

		MvcResult refreshed = mockMvc
			.perform(post("/api/v1/auth/refresh").cookie(refresh1).with(csrf()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
			.andExpect(jsonPath("$.expiresInSeconds").value(900))
			.andReturn();
		Cookie refresh2 = refreshCookie(refreshed);
		assertThat(refresh2).isNotNull();
		assertThat(refresh2.getValue()).isNotEqualTo(refresh1.getValue());

		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(refreshed)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email.toLowerCase()));

		// Replaying the already-rotated token is treated as reuse: 401 and the family is revoked.
		MvcResult reuse = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh1).with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REFRESH_REUSED"))
			.andReturn();
		assertThat(setCookieHeader(reuse, REFRESH_COOKIE)).contains("Max-Age=0");
		assertThat(setCookieHeader(reuse, "fieldsync_session")).contains("Max-Age=0");

		// The newest token in the family is now revoked as well.
		mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh2).with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REFRESH_REUSED"));

		Integer reuseAudits = jdbc.queryForObject("""
				select count(*) from audit_events
				where action = 'REFRESH_TOKEN_REUSE_DETECTED' and actor_user_id = ?
				""", Integer.class, userId(registered));
		assertThat(reuseAudits).isGreaterThanOrEqualTo(1);
	}

	@Test
	void refreshRequiresCsrfToken() throws Exception {
		MvcResult registered = register(uniqueEmail("Csrf"), "Csrf", UUID.randomUUID());
		Cookie refresh = refreshCookie(registered);

		mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		// The rejected request did not consume the token; a valid CSRF token succeeds.
		mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh).with(csrf()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken", not(emptyOrNullString())));
	}

	@Test
	void logoutRevokesTheRefreshFamilyAndClearsTheCookie() throws Exception {
		MvcResult registered = register(uniqueEmail("Logout"), "Logout", UUID.randomUUID());
		Cookie refresh = refreshCookie(registered);

		MvcResult loggedOut = mockMvc.perform(post("/api/v1/auth/logout").cookie(refresh).with(csrf()))
			.andExpect(status().isNoContent())
			.andReturn();
		assertThat(setCookieHeader(loggedOut, REFRESH_COOKIE)).contains("Max-Age=0");
		assertThat(setCookieHeader(loggedOut, "fieldsync_session")).contains("Max-Age=0");
		assertThat(setCookieHeader(loggedOut, XSRF_COOKIE)).isNotNull();

		mockMvc.perform(post("/api/v1/auth/refresh").cookie(refresh).with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REFRESH_REUSED"));

		// Logout is idempotent and works even without an active cookie.
		mockMvc.perform(post("/api/v1/auth/logout").with(csrf())).andExpect(status().isNoContent());
	}

	// ---------------------------------------------------------------- devices and token validation

	@Test
	void revokingADeviceBlocksItsAccessTokenAndRefreshSession() throws Exception {
		String email = uniqueEmail("Devices");
		UUID installA = UUID.randomUUID();
		UUID installB = UUID.randomUUID();
		MvcResult deviceARegistration = register(email, "Devices", installA);
		UUID userId = userId(deviceARegistration);
		UUID deviceA = deviceId(deviceARegistration);
		String tokenA = accessToken(deviceARegistration);
		Cookie refreshA = refreshCookie(deviceARegistration);

		MvcResult deviceBLogin = login(email, PASSWORD, installB).andExpect(status().isOk()).andReturn();
		UUID deviceB = deviceId(deviceBLogin);
		String tokenB = accessToken(deviceBLogin);

		mockMvc.perform(delete("/api/v1/devices/{id}", deviceA).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/devices").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(deviceB.toString()))
			.andExpect(jsonPath("$[0].status").value("ACTIVE"))
			.andExpect(jsonPath("$[1].id").value(deviceA.toString()))
			.andExpect(jsonPath("$[1].status").value("REVOKED"))
			.andExpect(jsonPath("$[1].revokedAt", not(emptyOrNullString())));

		// The revoked device's access token is rejected on its next request.
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));

		// Its refresh session is rejected with the explicit device error.
		mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshA).with(csrf()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("AUTH_DEVICE_REVOKED"));

		// The other device continues to work.
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
			.andExpect(status().isOk());

		// Revocation is idempotent and audited once.
		mockMvc.perform(delete("/api/v1/devices/{id}", deviceA).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
			.andExpect(status().isNoContent());
		Integer revocations = jdbc.queryForObject(
				"select count(*) from audit_events where action = 'DEVICE_REVOKED' and entity_id = ?", Integer.class,
				deviceA);
		assertThat(revocations).isEqualTo(1);

		// Signing in again from the revoked installation registers a fresh active device.
		MvcResult relogin = login(email, PASSWORD, installA).andExpect(status().isOk()).andReturn();
		UUID replacementDevice = deviceId(relogin);
		assertThat(replacementDevice).isNotEqualTo(deviceA);
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(relogin)))
			.andExpect(status().isOk());
		assertThat(userId(relogin)).isEqualTo(userId);
	}

	@Test
	void invalidAndMissingTokensAreRejectedWithProblemDetail() throws Exception {
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));

		mockMvc.perform(get("/api/v1/devices"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));
	}

	@Test
	void usersCannotRevokeAnotherUsersDevice() throws Exception {
		MvcResult alice = register(uniqueEmail("AliceOwner"), "Alice", UUID.randomUUID());
		MvcResult bob = register(uniqueEmail("BobOwner"), "Bob", UUID.randomUUID());
		UUID aliceDevice = deviceId(alice);

		mockMvc.perform(delete("/api/v1/devices/{id}", aliceDevice).header(HttpHeaders.AUTHORIZATION,
				"Bearer " + accessToken(bob)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DEVICE_NOT_FOUND"));

		// Alice's device remains active.
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(alice)))
			.andExpect(status().isOk());
	}

	// ---------------------------------------------------------------- helpers

	private MvcResult register(String email, String displayName, UUID installId) throws Exception {
		return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
			.content(json(registerPayload(email, displayName, installId))))
			.andExpect(status().isCreated())
			.andReturn();
	}

	private org.springframework.test.web.servlet.ResultActions login(String email, String password, UUID installId)
			throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("email", email);
		body.put("password", password);
		body.put("installId", installId.toString());
		body.put("deviceName", "Test browser");
		body.put("platform", "test");
		body.put("appVersion", "0.1.0");
		return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(body)));
	}

	private Map<String, Object> registerPayload(String email, String displayName, UUID installId) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("email", email);
		body.put("password", PASSWORD);
		body.put("displayName", displayName);
		body.put("installId", installId.toString());
		body.put("deviceName", "Test browser");
		body.put("platform", "test");
		body.put("appVersion", "0.1.0");
		return body;
	}

	private String json(Object value) throws Exception {
		return jsonMapper.writeValueAsString(value);
	}

	private static String uniqueEmail(String prefix) {
		return prefix.toLowerCase() + "-" + UUID.randomUUID() + "@example.com";
	}

	private static String accessToken(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.accessToken");
	}

	private static UUID userId(MvcResult result) throws Exception {
		return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8),
				"$.user.id"));
	}

	private static UUID deviceId(MvcResult result) throws Exception {
		return UUID.fromString(
				JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.device.id"));
	}

	private static Cookie refreshCookie(MvcResult result) {
		return result.getResponse().getCookie(REFRESH_COOKIE);
	}

	private static String setCookieHeader(MvcResult result, String cookieName) {
		MockHttpServletResponse response = result.getResponse();
		return response.getHeaders(HttpHeaders.SET_COOKIE)
			.stream()
			.filter(header -> header.startsWith(cookieName + "="))
			.findFirst()
			.orElseThrow(() -> new AssertionError("Missing Set-Cookie header for " + cookieName + "; headers="
					+ response.getHeaders(HttpHeaders.SET_COOKIE) + "; cookies="
					+ java.util.Arrays.toString(response.getCookies())));
	}

}

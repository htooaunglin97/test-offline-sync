package com.fieldsync.workspace;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import com.fieldsync.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WorkspaceAccessIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void ownerCreatesWorkspaceAndManagesMembersWithRoleEnforcement() throws Exception {
		Account alice = register("alice");
		Account bob = register("bob");

		MvcResult created = mockMvc
			.perform(post("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(alice))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json(Map.of("name", "Field Ops"))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Field Ops"))
			.andExpect(jsonPath("$.role").value("OWNER"))
			.andExpect(jsonPath("$.ownerUserId").value(alice.userId().toString()))
			.andReturn();
		UUID workspaceId = UUID.fromString(JsonPath.read(body(created), "$.id"));

		mockMvc.perform(get("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(alice)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[*].name", hasItem("Field Ops")));

		mockMvc.perform(get("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[*].name", not(hasItem("Field Ops"))));

		// Before being added, Bob cannot see or touch Alice's workspace.
		mockMvc.perform(get("/api/v1/workspaces/{id}", workspaceId).header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		// Owner adds Bob by email; email matching is case-insensitive.
		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(alice))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", bob.email().toUpperCase()))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.userId").value(bob.userId().toString()))
			.andExpect(jsonPath("$.role").value("MEMBER"));

		mockMvc.perform(get("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[*].name", hasItem("Field Ops")));

		mockMvc.perform(get("/api/v1/workspaces/{id}", workspaceId).header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("MEMBER"));

		mockMvc.perform(get("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].userId").value(alice.userId().toString()))
			.andExpect(jsonPath("$[0].role").value("OWNER"))
			.andExpect(jsonPath("$[1].userId").value(bob.userId().toString()))
			.andExpect(jsonPath("$[1].role").value("MEMBER"));

		// Members cannot perform owner-only operations.
		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(bob))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", alice.email()))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_OWNER_REQUIRED"));

		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, alice.userId())
			.header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_OWNER_REQUIRED"));

		// The owner cannot be removed, even by themselves.
		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, alice.userId())
			.header(HttpHeaders.AUTHORIZATION, bearer(alice)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CANNOT_REMOVE_OWNER"));

		// Owner removes Bob; access is lost on Bob's very next request.
		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, bob.userId())
			.header(HttpHeaders.AUTHORIZATION, bearer(alice)))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/workspaces/{id}", workspaceId).header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		mockMvc.perform(get("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[*].name", not(hasItem("Field Ops"))));

		// Bob's account is unaffected by losing workspace access.
		mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(bob)))
			.andExpect(status().isOk());

		// Audit rows carry the workspace, actor, and acting device.
		Integer createdAudit = jdbc.queryForObject("""
				select count(*) from audit_events
				where workspace_id = ? and action = 'WORKSPACE_CREATED' and actor_user_id = ? and device_id = ?
				""", Integer.class, workspaceId, alice.userId(), alice.deviceId());
		Integer addedAudit = jdbc.queryForObject("""
				select count(*) from audit_events
				where workspace_id = ? and action = 'MEMBER_ADDED' and actor_user_id = ? and entity_id = ?
				""", Integer.class, workspaceId, alice.userId(), bob.userId());
		Integer removedAudit = jdbc.queryForObject("""
				select count(*) from audit_events
				where workspace_id = ? and action = 'MEMBER_REMOVED' and actor_user_id = ? and entity_id = ?
				""", Integer.class, workspaceId, alice.userId(), bob.userId());
		assertThat(createdAudit).isEqualTo(1);
		assertThat(addedAudit).isEqualTo(1);
		assertThat(removedAudit).isEqualTo(1);
	}

	@Test
	void nonMembersAreDeniedOnEveryWorkspaceEndpoint() throws Exception {
		Account owner = register("owner");
		Account outsider = register("outsider");

		UUID workspaceId = createWorkspace(owner, "Restricted");
		UUID unknownWorkspaceId = UUID.randomUUID();

		mockMvc.perform(get("/api/v1/workspaces/{id}", workspaceId).header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		mockMvc.perform(get("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(outsider))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", outsider.email()))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, owner.userId())
			.header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		// Unknown workspace ids produce the same response as workspaces the user simply cannot access.
		mockMvc.perform(get("/api/v1/workspaces/{id}", unknownWorkspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(outsider)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));

		// The owner's members list was not modified by any of the rejected calls.
		mockMvc.perform(get("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void validationAndMembershipConflictsReturnStableErrorCodes() throws Exception {
		Account owner = register("validator");
		Account member = register("member");

		mockMvc.perform(post("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(owner))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("name", "   "))))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("name"));

		UUID workspaceId = createWorkspace(owner, "Validation Workspace");

		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(owner))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", "nobody-" + UUID.randomUUID() + "@example.com"))))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(owner))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", member.email()))))
			.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId)
			.header(HttpHeaders.AUTHORIZATION, bearer(owner))
			.contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", member.email()))))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("MEMBER_ALREADY_EXISTS"));

		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, UUID.randomUUID())
			.header(HttpHeaders.AUTHORIZATION, bearer(owner)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
	}

	@Test
	void allWorkspaceAndDeviceEndpointsRequireAuthentication() throws Exception {
		UUID workspaceId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();
		UUID deviceId = UUID.randomUUID();

		mockMvc.perform(get("/api/v1/workspaces")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/workspaces").contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("name", "No auth")))).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/workspaces/{id}", workspaceId)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/workspaces/{id}/members", workspaceId)).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/workspaces/{id}/members", workspaceId).contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("email", "someone@example.com")))).andExpect(status().isUnauthorized());
		mockMvc.perform(delete("/api/v1/workspaces/{id}/members/{userId}", workspaceId, userId))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/devices")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/devices").contentType(MediaType.APPLICATION_JSON)
			.content(json(Map.of("installId", UUID.randomUUID().toString())))).andExpect(status().isUnauthorized());
		mockMvc.perform(delete("/api/v1/devices/{id}", deviceId)).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
	}

	// ---------------------------------------------------------------- helpers

	private Account register(String prefix) throws Exception {
		String email = prefix + "-" + UUID.randomUUID() + "@example.com";
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("email", email);
		body.put("password", PASSWORD);
		body.put("displayName", prefix);
		body.put("installId", UUID.randomUUID().toString());
		body.put("deviceName", "Test browser");
		body.put("platform", "test");
		body.put("appVersion", "0.1.0");

		MvcResult result = mockMvc
			.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(body)))
			.andExpect(status().isCreated())
			.andReturn();
		String response = body(result);
		return new Account(UUID.fromString(JsonPath.read(response, "$.user.id")),
				UUID.fromString(JsonPath.read(response, "$.device.id")),
				JsonPath.read(response, "$.accessToken"), email);
	}

	private UUID createWorkspace(Account owner, String name) throws Exception {
		MvcResult result = mockMvc
			.perform(post("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json(Map.of("name", name))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id", not(emptyOrNullString())))
			.andReturn();
		return UUID.fromString(JsonPath.read(body(result), "$.id"));
	}

	private String json(Object value) throws Exception {
		return jsonMapper.writeValueAsString(value);
	}

	private static String body(MvcResult result) throws Exception {
		return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	private static String bearer(Account account) {
		return "Bearer " + account.accessToken();
	}

	private record Account(UUID userId, UUID deviceId, String accessToken, String email) {
	}

}

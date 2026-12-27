package com.fieldsync.sync;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import com.fieldsync.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SyncSchemaIntegrationTest {

	private static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void registrationAndWorkspaceCreationCreateSyncStreams() throws Exception {
		Account alice = register("streams");

		UUID personalWorkspaceId = jdbc.queryForObject(
				"select id from workspaces where owner_user_id = ?", UUID.class, alice.userId());
		Map<String, Object> personalStream = jdbc.queryForMap(
				"select last_change_seq, min_available_seq from sync_streams where workspace_id = ?",
				personalWorkspaceId);
		assertThat(((Number) personalStream.get("last_change_seq")).longValue()).isZero();
		assertThat(((Number) personalStream.get("min_available_seq")).longValue()).isZero();

		MvcResult created = mockMvc
			.perform(post("/api/v1/workspaces").header(HttpHeaders.AUTHORIZATION, bearer(alice))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json(Map.of("name", "Sync Workspace"))))
			.andExpect(status().isCreated())
			.andReturn();
		UUID workspaceId = UUID.fromString(JsonPath.read(body(created), "$.id"));

		Integer createdStreamCount = jdbc.queryForObject(
				"select count(*) from sync_streams where workspace_id = ?", Integer.class, workspaceId);
		assertThat(createdStreamCount).isEqualTo(1);

		// Every workspace owned by the user has exactly one stream row.
		Integer mismatchedWorkspaces = jdbc.queryForObject("""
				select count(*) from workspaces w
				left join sync_streams s on s.workspace_id = w.id
				where w.owner_user_id = ? and (s.workspace_id is null or s.last_change_seq <> 0)
				""", Integer.class, alice.userId());
		assertThat(mismatchedWorkspaces).isZero();
	}

	@Test
	void schemaConstraintsRejectInvalidSyncData() throws Exception {
		Account alice = register("constraints-alice");
		Account bob = register("constraints-bob");

		UUID aliceWorkspaceId = jdbc.queryForObject(
				"select id from workspaces where owner_user_id = ?", UUID.class, alice.userId());
		UUID bobWorkspaceId = jdbc.queryForObject(
				"select id from workspaces where owner_user_id = ?", UUID.class, bob.userId());

		UUID aliceProjectId = insertProject(aliceWorkspaceId, alice.userId());
		UUID bobProjectId = insertProject(bobWorkspaceId, bob.userId());

		// A work item's project must belong to the same workspace.
		assertThatThrownBy(() -> insertWorkItem(aliceWorkspaceId, bobProjectId, "Cross workspace", "TODO", "LOW",
				null, alice.userId()))
			.isInstanceOf(DataIntegrityViolationException.class);

		// A non-null assignee must be a member of the same workspace.
		assertThatThrownBy(() -> insertWorkItem(aliceWorkspaceId, aliceProjectId, "Foreign assignee", "TODO", "LOW",
				bob.userId(), alice.userId()))
			.isInstanceOf(DataIntegrityViolationException.class);

		// Enum and non-blank checks.
		assertThatThrownBy(() -> insertWorkItem(aliceWorkspaceId, aliceProjectId, "Bad status", "NOPE", "LOW", null,
				alice.userId()))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertWorkItem(aliceWorkspaceId, aliceProjectId, "   ", "TODO", "LOW", null,
				alice.userId()))
			.isInstanceOf(DataIntegrityViolationException.class);

		// Valid work item with the workspace owner as assignee is accepted.
		UUID validWorkItemId = insertWorkItem(aliceWorkspaceId, aliceProjectId, "Valid", "TODO", "LOW",
				alice.userId(), alice.userId());

		// Ledger operation_id is unique.
		UUID operationId = UUID.randomUUID();
		insertOperation(operationId, aliceWorkspaceId, alice.userId(), alice.deviceId(), aliceProjectId);
		assertThatThrownBy(
				() -> insertOperation(operationId, aliceWorkspaceId, alice.userId(), alice.deviceId(), aliceProjectId))
			.isInstanceOf(DataIntegrityViolationException.class);

		// Revision primary key is (workspace_id, entity_type, entity_id, version).
		UUID revisionEntityId = UUID.randomUUID();
		insertRevision(aliceWorkspaceId, "PROJECT", revisionEntityId, 1);
		assertThatThrownBy(() -> insertRevision(aliceWorkspaceId, "PROJECT", revisionEntityId, 1))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertRevision(aliceWorkspaceId, "UNKNOWN", revisionEntityId, 1))
			.isInstanceOf(DataIntegrityViolationException.class);

		// Change log primary key is (workspace_id, seq).
		insertChangeLog(aliceWorkspaceId, 1, "WORK_ITEM", validWorkItemId);
		assertThatThrownBy(() -> insertChangeLog(aliceWorkspaceId, 1, "WORK_ITEM", validWorkItemId))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertChangeLog(aliceWorkspaceId, 2, "UNKNOWN", validWorkItemId))
			.isInstanceOf(DataIntegrityViolationException.class);

		// Conflicts require a ledger row and valid enum values.
		assertThatThrownBy(() -> insertConflict(aliceWorkspaceId, UUID.randomUUID(), "FIELD_UPDATE"))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> insertConflict(aliceWorkspaceId, operationId, "NOT_A_CONFLICT"))
			.isInstanceOf(DataIntegrityViolationException.class);
		UUID conflictId = insertConflict(aliceWorkspaceId, operationId, "FIELD_UPDATE");
		assertThat(conflictId).isNotNull();

		// Stream invariants.
		assertThatThrownBy(() -> jdbc.update(
				"update sync_streams set last_change_seq = -1 where workspace_id = ?", aliceWorkspaceId))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbc.update(
				"update sync_streams set min_available_seq = 99 where workspace_id = ?", aliceWorkspaceId))
			.isInstanceOf(DataIntegrityViolationException.class);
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

	private UUID insertProject(UUID workspaceId, UUID createdBy) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				insert into projects (id, workspace_id, name, created_at, updated_at, created_by, updated_by,
				                      version, last_change_seq)
				values (?, ?, ?, now(), now(), ?, ?, 1, 1)
				""", id, workspaceId, "Project " + id, createdBy, createdBy);
		return id;
	}

	private UUID insertWorkItem(UUID workspaceId, UUID projectId, String title, String status, String priority,
			UUID assigneeId, UUID createdBy) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				insert into work_items (id, workspace_id, project_id, title, status, priority, assignee_id,
				                        created_at, updated_at, created_by, updated_by, version, last_change_seq)
				values (?, ?, ?, ?, ?, ?, ?, now(), now(), ?, ?, 1, 1)
				""", id, workspaceId, projectId, title, status, priority, assigneeId, createdBy, createdBy);
		return id;
	}

	private void insertOperation(UUID operationId, UUID workspaceId, UUID userId, UUID deviceId, UUID entityId) {
		jdbc.update("""
				insert into sync_operations (operation_id, workspace_id, user_id, device_id, client_seq,
				                             operation_type, entity_type, entity_id, request_hash, result,
				                             result_version, response, received_at, processed_at)
				values (?, ?, ?, ?, 1, 'CREATE', 'PROJECT', ?, 'hash', 'APPLIED', 1, '{}'::jsonb, now(), now())
				""", operationId, workspaceId, userId, deviceId, entityId);
	}

	private void insertRevision(UUID workspaceId, String entityType, UUID entityId, long version) {
		jdbc.update("""
				insert into record_revisions (workspace_id, entity_type, entity_id, version, data, changed_fields,
				                              deleted, created_at)
				values (?, ?, ?, ?, '{}'::jsonb, '[]'::jsonb, false, now())
				""", workspaceId, entityType, entityId, version);
	}

	private void insertChangeLog(UUID workspaceId, long seq, String entityType, UUID entityId) {
		jdbc.update("""
				insert into change_log (workspace_id, seq, entity_type, entity_id, entity_version, change_type,
				                        created_at)
				values (?, ?, ?, ?, 1, 'UPSERT', now())
				""", workspaceId, seq, entityType, entityId);
	}

	private UUID insertConflict(UUID workspaceId, UUID operationId, String conflictType) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				insert into sync_conflicts (id, operation_id, workspace_id, entity_type, entity_id, conflict_type,
				                            base_version, server_version, conflict_fields, local_snapshot,
				                            server_snapshot, status, created_at)
				values (?, ?, ?, 'PROJECT', ?, ?, 1, 2, '[]'::jsonb, '{}'::jsonb, '{}'::jsonb, 'OPEN', now())
				""", id, operationId, workspaceId, UUID.randomUUID(), conflictType);
		return id;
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

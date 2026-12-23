package com.fieldsync;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FieldSyncApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void contextLoadsWithMigratedSchema() {
		Integer appliedMigrations = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where success and version in ('1', '2')", Integer.class);
		Integer tables = jdbc.queryForObject("""
				select count(*) from information_schema.tables
				where table_schema = 'public'
				  and table_name in ('users', 'devices', 'refresh_tokens', 'workspaces', 'workspace_members', 'audit_events')
				""", Integer.class);

		assertThat(appliedMigrations).isEqualTo(2);
		assertThat(tables).isEqualTo(6);
	}

	@Test
	void protectedEndpointsRequireAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/ping"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.instance").value("/api/v1/ping"))
			.andExpect(jsonPath("$.timestamp").isNotEmpty());

		mockMvc.perform(get("/api/v1/workspaces"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_INVALID_TOKEN"));
	}

	@Test
	void pingReturnsServiceIdentityForAuthenticatedRequests() throws Exception {
		mockMvc.perform(get("/api/v1/ping").with(jwt()))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value("ok"))
			.andExpect(jsonPath("$.service").value("fieldsync-backend"))
			.andExpect(jsonPath("$.time").isNotEmpty());
	}

	@Test
	void actuatorHealthReportsUpWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void actuatorInfoExposesApplicationMetadataWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/actuator/info"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.app.name").value("FieldSync backend"));
	}

	@Test
	void unknownRouteReturnsProblemDetail() throws Exception {
		mockMvc.perform(get("/api/v1/does-not-exist").with(jwt()))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(404))
			.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
			.andExpect(jsonPath("$.title").value("Resource not found"))
			.andExpect(jsonPath("$.instance").value("/api/v1/does-not-exist"))
			.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void unsupportedMethodReturnsProblemDetail() throws Exception {
		mockMvc.perform(post("/api/v1/ping").with(jwt()))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
			.andExpect(header().exists("Allow"));
	}

}

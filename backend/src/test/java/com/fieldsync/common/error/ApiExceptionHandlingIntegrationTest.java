package com.fieldsync.common.error;

import com.fieldsync.TestcontainersConfiguration;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, ApiExceptionHandlingIntegrationTest.TestErrorController.class })
class ApiExceptionHandlingIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void apiExceptionUsesItsErrorCodeAndDetail() throws Exception {
		mockMvc.perform(get("/api/v1/test-errors/not-found").with(jwt()))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
			.andExpect(jsonPath("$.title").value("Resource not found"))
			.andExpect(jsonPath("$.detail").value("Work item 42 was not found."))
			.andExpect(jsonPath("$.instance").value("/api/v1/test-errors/not-found"))
			.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void validationErrorsIncludeFieldDetails() throws Exception {
		mockMvc.perform(post("/api/v1/test-errors/validate").with(jwt())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors", hasSize(1)))
			.andExpect(jsonPath("$.errors[0].field").value("name"))
			.andExpect(jsonPath("$.errors[0].message", not(emptyOrNullString())));
	}

	@Test
	void unexpectedErrorsDoNotLeakInternalMessages() throws Exception {
		mockMvc.perform(get("/api/v1/test-errors/unexpected").with(jwt()))
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
			.andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
			.andExpect(content().string(not(containsString("secret"))));
	}

	@RestController
	@RequestMapping("/api/v1/test-errors")
	static class TestErrorController {

		@GetMapping("/not-found")
		String notFound() {
			throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Work item 42 was not found.");
		}

		@PostMapping("/validate")
		String validate(@Valid @RequestBody TestPayload payload) {
			return payload.name();
		}

		@GetMapping("/unexpected")
		String unexpected() {
			throw new IllegalStateException("connection failed with secret=do-not-leak");
		}

	}

	record TestPayload(@NotBlank String name) {
	}

}

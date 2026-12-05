package com.beluga;

import com.beluga.integration_test.BaseIntegrationTest;
import org.junit.jupiter.api.TestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.HealthContributors;
import org.springframework.boot.health.registry.HealthContributorRegistry;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class HealthEndpointIntegrationTest extends BaseIntegrationTest {

	@Autowired
	private MockMvc mvc;
	@Autowired
	private HealthContributorRegistry healthContributorRegistry;

	@TestTemplate
	void shouldReturnUpForHealth() throws Exception {
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@TestTemplate
	void shouldNotShowDetailsForHealth() throws Exception {
		mvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.components").doesNotExist())
				.andExpect(jsonPath("$.details").doesNotExist());
	}

	@TestTemplate
	void shouldReturnUpForLiveness() throws Exception {
		mvc.perform(get("/actuator/health/liveness"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@TestTemplate
	void shouldReturnUpForReadiness() throws Exception {
		mvc.perform(get("/actuator/health/readiness"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	@TestTemplate
	void shouldIncludeDatabaseAndDiskSpaceInHealth() {
		final List<String> contributorNames = healthContributorRegistry.stream()
				.map(HealthContributors.Entry::name)
				.toList();

		assertThat(contributorNames).contains("db", "diskSpace");
	}

	@TestTemplate
	void shouldGet404ForOtherActuatorEndpoints() throws Exception {
		mvc.perform(get("/actuator/env"))
				.andExpect(status().isNotFound());
		mvc.perform(get("/actuator/info"))
				.andExpect(status().isNotFound());
		mvc.perform(get("/actuator/metrics"))
				.andExpect(status().isNotFound());
	}
}

package com.beluga.security;

import com.beluga.api.exception.factory.ErrorResponseDtoFactory;
import com.beluga.api.job.controller.JobController;
import com.beluga.api.job.validation.validator.JobNameValidator;
import com.beluga.logging.config.LoggingConfig;
import com.beluga.mapper.job.JobDefinitionMapper;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.security.config.SecurityConfig;
import com.beluga.security.filter.AuthenticationFilter;
import com.beluga.service.job.JobDefinitionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Starts only the web layer with an API security key configured, so the {@link AuthenticationFilter}
 * is registered as it is in the application. Persistence is mocked: only authentication is under test.
 */
@WebMvcTest(
		controllers = JobController.class,
		properties = "beluga.api.security.key=" + SecurityIntegrationTest.KEY
)
@Import({
		SecurityConfig.class,
		LoggingConfig.class,
		ErrorResponseDtoFactory.class
})
@EnableConfigurationProperties(BelugaScraperProperties.class)
class SecurityIntegrationTest {

	static final String KEY = "integration-test-key";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private JobNameValidator jobNameValidator;
	@MockitoBean
	private JobDefinitionMapper jobDefinitionMapper;
	@MockitoBean
	private JobDefinitionService jobDefinitionService;

	@Test
	void shouldReturnOkWithAuthorizationHeader() throws Exception {
		when(jobDefinitionService.getAllPaged(0, 1)).thenReturn(Page.empty());

		mvc.perform(get("/jobs?page=0&size=1")
						.header(AUTHORIZATION, "Bearer " + KEY))
				.andExpect(status().isOk());
	}

	@Test
	void shouldReturnUnauthorizedWithoutAuthorizationHeader() throws Exception {
		mvc.perform(get("/jobs?page=0&size=1"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void shouldReturnUnauthorizedWithIncorrectAuthorizationHeader() throws Exception {
		mvc.perform(get("/jobs?page=0&size=1")
					.header(AUTHORIZATION, "Bearer " + KEY + KEY))
				.andExpect(status().isUnauthorized());
	}
}
package com.beluga.api.execution.controller;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.job.dto.base.BaseExecutionConfigurationDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.integration_test.BaseIntegrationTest;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.net.URL;

import static org.instancio.Select.all;
import static org.instancio.Select.field;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class ExecutionControllerPerformanceIntegrationTest extends BaseIntegrationTest {

	private static final int NUMBER_OF_TASKS = 50_000;
	/**
	 * Slow enough that no task runs before the test pauses the execution.
	 */
	private static final double SLOW_TASKS_PER_SECOND = 0.1;

	@Autowired
	private MockMvc mvc;
	@Autowired
	private ObjectMapper objectMapper;

	@TestTemplate
	@Timeout(120)
	void shouldStartJobWithManyTasks() throws Exception {
		final ReadJobDefinitionDto jobDefinition = createJob();

		final MvcResult result = mvc.perform(post("/jobs/" + jobDefinition.getId() + "/executions"))
				.andExpect(status().isCreated())
				.andReturn();
		final ReadJobExecutionDto jobExecution = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobExecutionDto.class);

		mvc.perform(post("/jobs/" + jobDefinition.getId() + "/executions/" + jobExecution.getId() + "/pause"))
				.andExpect(status().isNoContent());

		mvc.perform(get("/jobs/" + jobDefinition.getId() + "/executions/" + jobExecution.getId() + "/tasks?page=0&size=1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(NUMBER_OF_TASKS));
	}

	ReadJobDefinitionDto createJob() throws Exception {
		final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(BaseExecutionConfigurationDto::getTasksPerSecond), SLOW_TASKS_PER_SECOND)
				.create();

		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(writeJobDefinitionDto))
				.contentType(APPLICATION_JSON)
		).andReturn();
		final ReadJobDefinitionDto jobDefinition = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobDefinitionDto.class);

		final UpdateTaskDto updateTaskDto = Instancio.of(UpdateTaskDto.class)
				.set(field(UpdateTaskDto::getUrls), Instancio.ofList(URL.class).size(NUMBER_OF_TASKS).withUnique(all(URL.class)).create())
				.create();
		mvc.perform(put("/jobs/" + jobDefinition.getId() + "/tasks")
				.content(objectMapper.writeValueAsString(updateTaskDto))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());

		return jobDefinition;
	}
}

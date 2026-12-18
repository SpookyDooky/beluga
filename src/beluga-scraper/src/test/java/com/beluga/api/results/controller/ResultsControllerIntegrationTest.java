package com.beluga.api.results.controller;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteExecutionConfigurationDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.execution.event.task.task_result.TaskResultStoredEvent;
import com.beluga.integration_test.BaseIntegrationTest;
import com.beluga.model.event.storable.payload.StringPayload;
import com.beluga.result_storage.ResultStorageService;
import com.beluga.scraping.ScrapingService;
import com.beluga.service.task.TaskExecutionEventHandler;
import org.awaitility.Awaitility;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.instancio.Select.field;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ResultsControllerIntegrationTest extends BaseIntegrationTest {
	
	@MockitoBean
	private ResultStorageService resultStorageService;
	@MockitoBean(answers = RETURNS_DEEP_STUBS)
	private ScrapingService scrapingService;
	
	@Autowired
	private MockMvc mvc;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private TaskExecutionEventHandler taskExecutionEventHandler;

	@TestTemplate
	void shouldGetTaskResult() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob(
				Instancio.of(WriteJobDefinitionDto.class)
						.set(
								field(WriteJobDefinitionDto::getExecution),
								Instancio.of(WriteExecutionConfigurationDto.class)
										.set(field(WriteExecutionConfigurationDto::getTasksPerSecond), 10.0)
										.create()
						).create()
		);
		
		// Add tasks to job
		final UpdateTaskDto updateTaskDto = Instancio.create(UpdateTaskDto.class);
		mvc.perform(put("/jobs/" + readJobDefinitionDto.getId() + "/tasks")
				.content(objectMapper.writeValueAsString(updateTaskDto))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());
		
		// Start job
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
				.andExpect(status().isCreated());
		
		Thread.sleep(1000);
		// Retrieve latest execution
		final MvcResult latestExecutionResult = mvc.perform(
				get("/jobs/" + readJobDefinitionDto.getId() + "/executions/latest")
		).andReturn();
		
		final ReadJobExecutionDto readJobExecutionDto = objectMapper.readValue(
				latestExecutionResult.getResponse().getContentAsByteArray(),
				ReadJobExecutionDto.class
		);
		
		// Retrieve the tasks of the job execution
		final MvcResult taskExecutionsResult = mvc.perform(
				get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/tasks?page=0&size=1")
		).andReturn();
		
		final List<ReadTaskExecutionDto> taskExecutions = objectMapper.convertValue(
				objectMapper.readTree(taskExecutionsResult.getResponse().getContentAsByteArray()).get("content"),
				new TypeReference<List<ReadTaskExecutionDto>>() {}
		);
		
		final List<Object> expectedTaskResult = List.of(Map.of("property", "value"));
		final byte[] rawExpectedTaskResultData = objectMapper.writeValueAsString(expectedTaskResult).getBytes();
		when(resultStorageService.retrieve(any())).thenReturn(rawExpectedTaskResultData);

		// Add a result file
		taskExecutionEventHandler.onTaskResultStored(new TaskResultStoredEvent(
				readJobDefinitionDto.getId(),
				readJobExecutionDto.getId(),
				taskExecutions.getFirst().getId(),
				"/data",
				"data.json",
				new StringPayload("a")
		));

		// The result file is added asynchronously
		Awaitility.await()
				.atMost(Duration.ofSeconds(10))
				.untilAsserted(() -> mvc.perform(
						get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/tasks/" + taskExecutions.getFirst().getId() + "/results")
				).andExpect(status().isOk()));
	}

	ReadJobDefinitionDto createJob() throws Exception {
		final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.create(WriteJobDefinitionDto.class);
		return createJob(writeJobDefinitionDto);
	}
	
	ReadJobDefinitionDto createJob(final WriteJobDefinitionDto writeJobDefinitionDto) throws Exception {
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(writeJobDefinitionDto))
				.contentType(APPLICATION_JSON)
		).andReturn();
		
		final byte[] expectedContent = result.getResponse()
				.getContentAsByteArray();
		
		return objectMapper.readValue(expectedContent, ReadJobDefinitionDto.class);
	}
	
	/**
	 * Should throw an exception when the job definition is not found.
	 */
	@TestTemplate
	void shouldGet404WhenGettingTaskResult1() throws Exception {
		mvc.perform(get("/jobs/123/executions/321/tasks/4/results"))
				.andExpect(status().isNotFound());
	}
	
	/**
	 * Should throw an exception when the job execution does not belong to the job definition.
	 */
	@TestTemplate
	void shouldGet404WhenGettingTaskResult2() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		
		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/321/tasks/4/results"))
				.andExpect(status().isNotFound());
	}
}
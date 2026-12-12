package com.beluga.api.execution.controller;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.job.dto.base.BaseExecutionConfigurationDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.integration_test.BaseIntegrationTest;
import com.beluga.result_storage.file_system.FileSystemResultDataStoreProvider;
import org.awaitility.Awaitility;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.CoreMatchers.containsString;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ExecutionControllerIntegrationTest extends BaseIntegrationTest {

	/**
	 * Slow enough that an execution is still running while a test pauses, resumes or stops it: the first task is only
	 * dispatched after a jitter of several seconds.
	 */
	private static final double SLOW_TASKS_PER_SECOND = 0.1;

	@MockitoBean(answers = RETURNS_DEEP_STUBS)
	private FileSystemResultDataStoreProvider fileSystemResultDataStoreProvider;

	@Autowired
	private MockMvc mvc;
	@Autowired
	private ObjectMapper objectMapper;

	@TestTemplate
	void shouldStart() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();

		final MvcResult result = mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
				.andExpect(status().isCreated())
				.andReturn();

		final ReadJobExecutionDto readJobExecutionDto = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobExecutionDto.class);
		assertEquals("http://localhost/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId(), result.getResponse().getHeader("Location"));
	}

	ReadJobDefinitionDto createJob() throws Exception {
		final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(BaseExecutionConfigurationDto::getTasksPerSecond), SLOW_TASKS_PER_SECOND)
				.create();

		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(writeJobDefinitionDto))
				.contentType(APPLICATION_JSON)
		).andReturn();

		final byte[] expectedContent = result.getResponse().getContentAsByteArray();
		final ReadJobDefinitionDto readJobDefinitionDto = objectMapper.readValue(expectedContent, ReadJobDefinitionDto.class);

		addTasks(readJobDefinitionDto.getId());

		return readJobDefinitionDto;
	}

	void addTasks(final Long jobDefinitionId) throws Exception {
		final UpdateTaskDto updateTaskDto = Instancio.create(UpdateTaskDto.class);
		mvc.perform(put("/jobs/" + jobDefinitionId + "/tasks")
				.content(objectMapper.writeValueAsString(updateTaskDto))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());
	}

	ReadJobExecutionDto startExecution(final Long jobDefinitionId) throws Exception {
		final MvcResult result = mvc.perform(post("/jobs/" + jobDefinitionId + "/executions"))
				.andExpect(status().isCreated())
				.andReturn();

		return objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobExecutionDto.class);
	}

	@TestTemplate
	void shouldGet404ForStartOfNonExistingJob() throws Exception {
		mvc.perform(post("/jobs/99999999/executions"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet409ForStartWhileExecutionIsRunning() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.errors[0]").value(containsString(readJobExecutionDto.getId().toString())));
	}

	@TestTemplate
	void shouldCreateOnlyOneExecutionForSimultaneousStarts() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final CountDownLatch startSignal = new CountDownLatch(1);
		final Callable<Integer> start = () -> {
			startSignal.await();
			return mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
					.andReturn()
					.getResponse()
					.getStatus();
		};

		final ExecutorService executorService = Executors.newFixedThreadPool(2);
		try {
			final Future<Integer> firstStart = executorService.submit(start);
			final Future<Integer> secondStart = executorService.submit(start);
			startSignal.countDown();

			final List<Integer> statuses = new ArrayList<>(List.of(firstStart.get(), secondStart.get()));
			statuses.sort(Integer::compareTo);

			assertEquals(List.of(201, 409), statuses);
		} finally {
			executorService.shutdownNow();
		}

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	@TestTemplate
	void shouldStop() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/stop"))
				.andExpect(status().isNoContent());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
				.andExpect(jsonPath("$.status").value("STOPPED"));
	}

	@TestTemplate
	void shouldGet404ForStopOfNonExistingJob() throws Exception {
		mvc.perform(post("/jobs/123456789/executions/321/stop"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldPause() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		// PAUSING until the executor has no tasks of the run left, then PAUSED
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));
	}

	@TestTemplate
	void shouldGet409ForResumeWhilePausing() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		// Once ACTIVE, the run waits several seconds for the rate limiter before it polls the queue again, so it stays
		// PAUSING for that long after the pause
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("ACTIVE")));

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/resume"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.errors[0]").value(containsString("PAUSING")));
	}

	@TestTemplate
	void shouldGet409ForPauseAfterStop() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/stop"))
				.andExpect(status().isNoContent());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.errors[0]").value(containsString("STOPPED")));
	}

	@TestTemplate
	void shouldGet404ForPauseOfNonExistingJob() throws Exception {
		mvc.perform(post("/jobs/999999/executions/321/pause"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForPauseOfNonExistingExecution() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/999999/pause"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForPauseOfExecutionOfAnotherJob() throws Exception {
		final ReadJobDefinitionDto jobWithExecution = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(jobWithExecution.getId());
		final ReadJobDefinitionDto otherJob = createJob();

		mvc.perform(post("/jobs/" + otherJob.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldResume() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/resume"))
				.andExpect(status().isNoContent());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
				.andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@TestTemplate
	void shouldGet409ForResumeOfExecutionThatIsNotPaused() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/resume"))
				.andExpect(status().isConflict());
	}

	@TestTemplate
	void shouldGet404ForResumeOfNonExistingJob() throws Exception {
		mvc.perform(post("/jobs/1234567/executions/321/resume"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGetLatestExecution() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/latest"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(readJobExecutionDto.getId()));
	}

	@TestTemplate
	void shouldGet404ForRetrievingLatestExecutionIfJobDoesNotExist() throws Exception {
		mvc.perform(get("/jobs/123/executions/latest"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForRetrievingLatestExecutionIfJobHasNoExecutions() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/latest"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldRetrieveExecutions() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		startExecution(readJobDefinitionDto.getId());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	@TestTemplate
	void shouldGet404ForRetrievingExecutionsForNonExistingJob() throws Exception {
		mvc.perform(get("/jobs/123456789/executions"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGetExecution() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
				.andExpect(status().isOk());
	}

	@TestTemplate
	void shouldGet404ForRetrievingExecutionOfNonExistingJob() throws Exception {
		mvc.perform(get("/jobs/12345678/executions/321"))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForRetrievingNonExistingExecutionFromJob() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/321"))
				.andExpect(status().isNotFound());
	}
}

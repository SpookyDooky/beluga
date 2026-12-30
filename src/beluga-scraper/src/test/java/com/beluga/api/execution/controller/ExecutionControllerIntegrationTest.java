package com.beluga.api.execution.controller;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.job.dto.base.BaseExecutionConfigurationDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.ReadTaskDefinitionDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.integration_test.BaseIntegrationTest;
import com.beluga.result_storage.file_system.FileSystemResultDataStoreProvider;
import com.beluga.scraping.ScrapingService;
import com.beluga.scraping.model.ScrapingResult;
import org.awaitility.Awaitility;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.net.URL;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
	/**
	 * Fast enough that an execution finishes its tasks within a few seconds, and slow enough that a test can pause it
	 * after some, but not all, of its tasks have run.
	 */
	private static final double FAST_TASKS_PER_SECOND = 2;
	private static final int NUMBER_OF_TASKS_OF_FAST_JOB = 10;
	/**
	 * Large enough that one page holds all tasks of the jobs in these tests.
	 */
	private static final int TASK_PAGE_SIZE = 100;

	@MockitoBean(answers = RETURNS_DEEP_STUBS)
	private FileSystemResultDataStoreProvider fileSystemResultDataStoreProvider;
	@MockitoBean
	private ScrapingService scrapingService;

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

	ReadJobDefinitionDto createFastJob() throws Exception {
		final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(BaseExecutionConfigurationDto::getTasksPerSecond), FAST_TASKS_PER_SECOND)
				.create();

		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(writeJobDefinitionDto))
				.contentType(APPLICATION_JSON)
		).andReturn();

		final ReadJobDefinitionDto readJobDefinitionDto = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobDefinitionDto.class);

		final UpdateTaskDto updateTaskDto = Instancio.of(UpdateTaskDto.class)
				.set(field(UpdateTaskDto::getUrls), Instancio.ofList(URL.class).size(NUMBER_OF_TASKS_OF_FAST_JOB).create())
				.create();
		mvc.perform(put("/jobs/" + readJobDefinitionDto.getId() + "/tasks")
				.content(objectMapper.writeValueAsString(updateTaskDto))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());

		return readJobDefinitionDto;
	}

	List<ReadTaskExecutionDto> getTaskExecutions(final Long jobDefinitionId,
	                                             final Long jobExecutionId) throws Exception {
		return getTaskExecutions(jobDefinitionId, jobExecutionId, 0, TASK_PAGE_SIZE);
	}

	List<ReadTaskExecutionDto> getTaskExecutions(final Long jobDefinitionId,
	                                             final Long jobExecutionId,
	                                             final int page,
	                                             final int size) throws Exception {
		final MvcResult result = mvc.perform(get("/jobs/" + jobDefinitionId + "/executions/" + jobExecutionId + "/tasks?page=" + page + "&size=" + size))
				.andExpect(status().isOk())
				.andReturn();

		return objectMapper.convertValue(
				objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("content"),
				new TypeReference<List<ReadTaskExecutionDto>>() {}
		);
	}

	long countTasksWithStatus(final List<ReadTaskExecutionDto> taskExecutions,
	                          final TaskStatus status) {
		return taskExecutions.stream()
				.map(ReadTaskExecutionDto::getStatus)
				.filter(taskStatus -> taskStatus == status)
				.count();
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
	void shouldStopPausedTasksWhenStoppingPausedExecution() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		// Pause execution
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		// Wait until execution has been paused
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		// Stop execution
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/stop"))
				.andExpect(status().isNoContent());

		// Verify all tasks have STOPPED as status
		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId());
		assertEquals(taskExecutions.size(), countTasksWithStatus(taskExecutions, TaskStatus.STOPPED));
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

		// Pause execution
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		// Wait until execution has been paused
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));
	}

	@TestTemplate
	void shouldPauseAllTasksWhenPausingRightAfterStart() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		// Pause execution
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		// Wait until execution has been paused
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		// Verify all tasks have been paused
		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId());
		assertEquals(taskExecutions.size(), countTasksWithStatus(taskExecutions, TaskStatus.PAUSED));
	}

	@TestTemplate
	void shouldPauseRemainingTasksWhenPausingDuringDispatch() throws Exception {
		when(scrapingService.scrape(any(), any())).thenReturn(Instancio.create(ScrapingResult.class));
		final ReadJobDefinitionDto readJobDefinitionDto = createFastJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		// Wait until at least one task has completed
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.until(() -> countTasksWithStatus(getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId()), TaskStatus.COMPLETED) > 0);

		// Pause execution
		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		// Wait until execution has been paused
		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		// Verify that the tasks that are completed plus the tasks that are paused are equal to the total task count
		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId());
		assertTrue(countTasksWithStatus(taskExecutions, TaskStatus.PAUSED) > 0);
		assertEquals(
				NUMBER_OF_TASKS_OF_FAST_JOB,
				countTasksWithStatus(taskExecutions, TaskStatus.COMPLETED) + countTasksWithStatus(taskExecutions, TaskStatus.PAUSED)
		);
	}

	@TestTemplate
	void shouldGet409ForResumeWhilePausing() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		// Once ACTIVE, the run waits several seconds for the rate limiter before it claims a task again, so it stays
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
	void shouldCompleteResumedExecutionWithoutRunningAnyTaskTwice() throws Exception {
		when(scrapingService.scrape(any(), any())).thenReturn(Instancio.create(ScrapingResult.class));
		final ReadJobDefinitionDto readJobDefinitionDto = createFastJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.until(() -> countTasksWithStatus(getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId()), TaskStatus.COMPLETED) > 0);

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/pause"))
				.andExpect(status().isNoContent());

		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		mvc.perform(post("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/resume"))
				.andExpect(status().isNoContent());

		Awaitility.await()
				.atMost(Duration.ofSeconds(30))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId()))
						.andExpect(jsonPath("$.status").value("COMPLETED")));

		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId());
		assertEquals(NUMBER_OF_TASKS_OF_FAST_JOB, countTasksWithStatus(taskExecutions, TaskStatus.COMPLETED));

		// Startup recovery may also run executions left in the database by other tests, so only this job's urls count.
		final List<String> taskUrls = taskExecutions.stream()
				.map(readTaskExecutionDto -> readTaskExecutionDto.getUrl().toExternalForm())
				.sorted()
				.toList();
		final ArgumentCaptor<URL> urlArgumentCaptor = ArgumentCaptor.forClass(URL.class);
		verify(scrapingService, atLeast(NUMBER_OF_TASKS_OF_FAST_JOB)).scrape(urlArgumentCaptor.capture(), any());
		final List<String> scrapedTaskUrls = urlArgumentCaptor.getAllValues().stream()
				.map(URL::toExternalForm)
				.filter(taskUrls::contains)
				.sorted()
				.toList();
		assertEquals(taskUrls, scrapedTaskUrls);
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
		mvc.perform(get("/jobs/123456/executions/latest"))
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

	@TestTemplate
	void shouldGet404ForRetrievingExecutionOfAnotherJob() throws Exception {
		final ReadJobDefinitionDto jobWithExecution = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(jobWithExecution.getId());
		final ReadJobDefinitionDto otherJob = createJob();

		mvc.perform(get("/jobs/" + otherJob.getId() + "/executions/" + readJobExecutionDto.getId()))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGetTaskExecutions() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		final MvcResult taskDefinitionsResult = mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/tasks"))
				.andExpect(status().isOk())
				.andReturn();
		final List<ReadTaskDefinitionDto> taskDefinitions = objectMapper.readValue(
				taskDefinitionsResult.getResponse().getContentAsByteArray(),
				new TypeReference<List<ReadTaskDefinitionDto>>() {}
		);

		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId());

		// One task execution for every task of the job
		assertEquals(
				taskDefinitions.stream().map(taskDefinition -> taskDefinition.getUrl().toString()).sorted().toList(),
				taskExecutions.stream().map(taskExecution -> taskExecution.getUrl().toString()).sorted().toList()
		);
	}

	@TestTemplate
	void shouldGet404ForRetrievingTaskExecutionsOfNonExistingJob() throws Exception {
		mvc.perform(get("/jobs/12345678/executions/321/tasks?page=0&size=" + TASK_PAGE_SIZE))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForRetrievingTaskExecutionsOfNonExistingExecution() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob();

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/321/tasks?page=0&size=" + TASK_PAGE_SIZE))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGet404ForRetrievingTaskExecutionsOfExecutionOfAnotherJob() throws Exception {
		final ReadJobDefinitionDto jobWithExecution = createJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(jobWithExecution.getId());
		final ReadJobDefinitionDto otherJob = createJob();

		mvc.perform(get("/jobs/" + otherJob.getId() + "/executions/" + readJobExecutionDto.getId() + "/tasks?page=0&size=" + TASK_PAGE_SIZE))
				.andExpect(status().isNotFound());
	}

	@TestTemplate
	void shouldGetTaskExecutionsPerPage() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createFastJob();
		final ReadJobExecutionDto readJobExecutionDto = startExecution(readJobDefinitionDto.getId());

		mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + readJobExecutionDto.getId() + "/tasks?page=0&size=4"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(NUMBER_OF_TASKS_OF_FAST_JOB))
				.andExpect(jsonPath("$.totalPages").value(3))
				.andExpect(jsonPath("$.content.length()").value(4));

		final List<ReadTaskExecutionDto> firstPage = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId(), 0, 4);
		final List<ReadTaskExecutionDto> secondPage = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId(), 1, 4);
		final List<ReadTaskExecutionDto> lastPage = getTaskExecutions(readJobDefinitionDto.getId(), readJobExecutionDto.getId(), 2, 4);

		// Together the pages hold every task once, ordered by id
		final List<Long> taskExecutionIds = new ArrayList<>();
		firstPage.forEach(taskExecution -> taskExecutionIds.add(taskExecution.getId()));
		secondPage.forEach(taskExecution -> taskExecutionIds.add(taskExecution.getId()));
		lastPage.forEach(taskExecution -> taskExecutionIds.add(taskExecution.getId()));
		assertEquals(2, lastPage.size());
		assertEquals(NUMBER_OF_TASKS_OF_FAST_JOB, taskExecutionIds.size());
		assertEquals(taskExecutionIds.stream().distinct().sorted().toList(), taskExecutionIds);
	}

	@TestTemplate
	void shouldGet400ForRetrievingTaskExecutionsWithoutPage() throws Exception {
		mvc.perform(get("/jobs/123/executions/321/tasks"))
				.andExpect(status().isBadRequest());
	}
}

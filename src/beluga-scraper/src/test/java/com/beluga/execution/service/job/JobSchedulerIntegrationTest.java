package com.beluga.execution.service.job;

import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.job.dto.base.BaseExecutionConfigurationDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.integration_test.BaseIntegrationTest;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;
import com.beluga.persistence.repository.JobDefinitionRepository;
import com.beluga.persistence.repository.JobExecutionRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.net.URL;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.instancio.Select.all;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Puts executions in the state the application leaves them in when it stops while they run, and recovers them.
 */
@AutoConfigureMockMvc
class JobSchedulerIntegrationTest extends BaseIntegrationTest {

	private static final double FAST_TASKS_PER_SECOND = 2;

	@MockitoBean(answers = RETURNS_DEEP_STUBS)
	private FileSystemResultDataStoreProvider fileSystemResultDataStoreProvider;
	@MockitoBean
	private ScrapingService scrapingService;

	@Autowired
	private MockMvc mvc;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private JobScheduler jobScheduler;
	@Autowired
	private JobDefinitionRepository jobDefinitionRepository;
	@Autowired
	private JobExecutionRepository jobExecutionRepository;
	@Autowired
	private PlatformTransactionManager transactionManager;

	@TestTemplate
	void shouldCompleteActiveExecutionWhenRecovered() throws Exception {
		when(scrapingService.scrape(any(), any())).thenReturn(Instancio.create(ScrapingResult.class));
		final ReadJobDefinitionDto readJobDefinitionDto = createJob(3);
		// The application stopped while the second task was running.
		final Long jobExecutionId = createExecution(
				readJobDefinitionDto.getId(),
				JobStatus.ACTIVE,
				List.of(TaskStatus.COMPLETED, TaskStatus.ACTIVE, TaskStatus.PLANNED)
		);

		jobScheduler.startOutstandingJobs();

		Awaitility.await()
				.atMost(Duration.ofSeconds(30))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + jobExecutionId))
						.andExpect(jsonPath("$.status").value("COMPLETED")));

		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), jobExecutionId);
		assertEquals(Map.of(TaskStatus.COMPLETED, 3L), countTasksByStatus(taskExecutions));
		// Only the task that was cut off and the planned task run. Startup recovery may also run executions left in the
		// database by other tests, so only this job's urls count.
		final List<String> taskUrls = taskExecutions.stream()
				.map(readTaskExecutionDto -> readTaskExecutionDto.getUrl().toExternalForm())
				.toList();
		final ArgumentCaptor<URL> urlArgumentCaptor = ArgumentCaptor.forClass(URL.class);
		verify(scrapingService, atLeast(2)).scrape(urlArgumentCaptor.capture(), any());
		final long scrapesOfTaskUrls = urlArgumentCaptor.getAllValues().stream()
				.map(URL::toExternalForm)
				.filter(taskUrls::contains)
				.count();
		assertEquals(2, scrapesOfTaskUrls);
	}

	@TestTemplate
	void shouldPausePausingExecutionAndItsCutOffTasksWhenRecovered() throws Exception {
		final ReadJobDefinitionDto readJobDefinitionDto = createJob(3);
		// The application stopped while the second task was running, after the execution was paused.
		final Long jobExecutionId = createExecution(
				readJobDefinitionDto.getId(),
				JobStatus.PAUSING,
				List.of(TaskStatus.COMPLETED, TaskStatus.ACTIVE, TaskStatus.PAUSED)
		);

		jobScheduler.startOutstandingJobs();

		Awaitility.await()
				.atMost(Duration.ofSeconds(15))
				.untilAsserted(() -> mvc.perform(get("/jobs/" + readJobDefinitionDto.getId() + "/executions/" + jobExecutionId))
						.andExpect(jsonPath("$.status").value("PAUSED")));

		final List<ReadTaskExecutionDto> taskExecutions = getTaskExecutions(readJobDefinitionDto.getId(), jobExecutionId);
		assertEquals(Map.of(TaskStatus.COMPLETED, 1L, TaskStatus.PAUSED, 2L), countTasksByStatus(taskExecutions));
	}

	ReadJobDefinitionDto createJob(final int numberOfTasks) throws Exception {
		final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(BaseExecutionConfigurationDto::getTasksPerSecond), FAST_TASKS_PER_SECOND)
				.create();

		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(writeJobDefinitionDto))
				.contentType(APPLICATION_JSON)
		).andReturn();
		final ReadJobDefinitionDto readJobDefinitionDto = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobDefinitionDto.class);

		final UpdateTaskDto updateTaskDto = Instancio.of(UpdateTaskDto.class)
				.set(field(UpdateTaskDto::getUrls), Instancio.ofList(URL.class).size(numberOfTasks).withUnique(all(URL.class)).create())
				.create();
		mvc.perform(put("/jobs/" + readJobDefinitionDto.getId() + "/tasks")
				.content(objectMapper.writeValueAsString(updateTaskDto))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());

		return readJobDefinitionDto;
	}

	/**
	 * Creates an execution of a job with a task for each of the given statuses, one per task definition.
	 */
	Long createExecution(final Long jobDefinitionId,
	                     final JobStatus status,
	                     final List<TaskStatus> taskStatuses) {
		return new TransactionTemplate(transactionManager).execute(transactionStatus -> {
			final JobDefinition jobDefinition = jobDefinitionRepository.findById(jobDefinitionId).orElseThrow();

			final JobExecution jobExecution = new JobExecution();
			jobExecution.setStatus(status);
			jobDefinition.addExecution(jobExecution);

			final List<TaskDefinition> taskDefinitions = jobDefinition.getTaskDefinitions();
			for (int i = 0; i < taskStatuses.size(); i++) {
				final TaskExecution taskExecution = new TaskExecution();
				taskExecution.setTaskDefinition(taskDefinitions.get(i));
				taskExecution.setStatus(taskStatuses.get(i));
				jobExecution.addTask(taskExecution);
			}

			return jobExecutionRepository.saveAndFlush(jobExecution).getId();
		});
	}

	List<ReadTaskExecutionDto> getTaskExecutions(final Long jobDefinitionId,
	                                             final Long jobExecutionId) throws Exception {
		// One page holds all tasks of the jobs in these tests
		final MvcResult result = mvc.perform(get("/jobs/" + jobDefinitionId + "/executions/" + jobExecutionId + "/tasks?page=0&size=100"))
				.andExpect(status().isOk())
				.andReturn();

		return objectMapper.convertValue(
				objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("content"),
				new TypeReference<List<ReadTaskExecutionDto>>() {}
		);
	}

	Map<TaskStatus, Long> countTasksByStatus(final List<ReadTaskExecutionDto> taskExecutions) {
		return taskExecutions.stream()
				.collect(Collectors.groupingBy(ReadTaskExecutionDto::getStatus, Collectors.counting()));
	}
}

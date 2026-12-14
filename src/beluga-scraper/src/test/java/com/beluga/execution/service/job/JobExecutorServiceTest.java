package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobRunEndedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.model.job.ExecutionConfiguration;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.execution.service.worker.Worker;
import com.beluga.logging.ContextLogger;
import com.beluga.mapper.task.TaskMapper;
import com.beluga.service.task.TaskExecutionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobExecutorServiceTest {
	
	@Mock
	private ContextLogger logger;
	@Mock
	private ApplicationEventPublisher applicationEventPublisher;
	@Mock
	private TaskExecutionService taskExecutionService;
	@Mock
	private Worker worker;
	@Mock
	private TaskMapper taskMapper;

	@InjectMocks
	private JobExecutorService jobExecutorService;
	
	@Captor
	private ArgumentCaptor<JobStartedEvent> jobStartedEventArgumentCaptor;
	@Captor
	private ArgumentCaptor<JobRunEndedEvent> jobRunEndedEventArgumentCaptor;

	@Test
	void shouldPublishJobStartedEvent() {
		final Job job = createJob();
		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.empty());

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(jobStartedEventArgumentCaptor.capture());
		final JobStartedEvent jobStartedEvent = jobStartedEventArgumentCaptor.getValue();

		assertEquals(job.getJobDefinitionId(), jobStartedEvent.getJobDefinitionId());
		assertEquals(job.getId(), jobStartedEvent.getJobExecutionId());
	}

	@Test
	void shouldExecuteClaimedTask() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task task = mock();

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(task);

		executeWithTimeout(job);

		verify(worker).execute(task);
	}

	@Test
	void shouldNotExecuteAnyTaskWhenNoTaskIsPlanned() {
		final Job job = createJob();
		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.empty());

		executeWithTimeout(job);

		verifyNoInteractions(worker);
	}

	@Test
	void shouldPublishJobRunEndedEventWhenNoTaskIsPlanned() {
		final Job job = createJob();
		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.empty());

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(jobRunEndedEventArgumentCaptor.capture());
		final JobRunEndedEvent jobRunEndedEvent = jobRunEndedEventArgumentCaptor.getValue();

		assertEquals(job.getJobDefinitionId(), jobRunEndedEvent.getJobDefinitionId());
		assertEquals(job.getId(), jobRunEndedEvent.getJobExecutionId());
	}

	@Test
	void shouldPublishJobRunEndedEventWhenAllTasksAreDone() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task task = mock();

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(task);
		when(taskExecutionService.hasTasksWithStatus(job.getId(), List.of(TaskStatus.ACTIVE))).thenReturn(
				true,
				false
		);

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobRunEndedEvent.class));
	}

	@Test
	void shouldPublishJobRunEndedEventOnlyAfterRunningTasksHaveFinished() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task runningTask = mock();
		final AtomicBoolean taskRunning = new AtomicBoolean(true);

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(runningTask);
		when(taskExecutionService.hasTasksWithStatus(job.getId(), List.of(TaskStatus.ACTIVE))).thenAnswer(invocation -> taskRunning.get());

		new Thread(() -> jobExecutorService.execute(job)).start();
		// The run has dispatched runningTask, found no more planned tasks and is now waiting for runningTask to finish.
		verify(taskExecutionService, timeout(5_000).times(2)).claimNextPlannedTask(job.getId());
		verify(applicationEventPublisher, after(500).never()).publishEvent(any(JobRunEndedEvent.class));

		// runningTask finishes, so the execution has no ACTIVE task left
		taskRunning.set(false);
		verify(applicationEventPublisher, timeout(5_000)).publishEvent(any(JobRunEndedEvent.class));
	}

	@Test
	void shouldEndRunWithoutWaitingOutTheRateWhenNoPlannedTaskIsLeft() {
		// At 0.01 tasks per second the run waits 2 to 5 seconds of jitter before its first claim
		final Job job = Instancio.of(Job.class)
				.set(
						field(Job::getExecutionConfiguration),
						Instancio.of(ExecutionConfiguration.class)
								.set(field(ExecutionConfiguration::getTasksPerSecond), 0.01)
								.create()
				).create();
		// A pause or stop has left no PLANNED task while the run is waiting
		when(taskExecutionService.hasTasksWithStatus(job.getId(), List.of(TaskStatus.PLANNED))).thenReturn(false);

		assertTimeoutPreemptively(Duration.ofSeconds(3), () -> jobExecutorService.execute(job));

		verify(taskExecutionService, never()).claimNextPlannedTask(any());
		verify(applicationEventPublisher).publishEvent(any(JobRunEndedEvent.class));
	}

	private Job createJob() {
		return Instancio.of(Job.class)
				.set(
						field(Job::getExecutionConfiguration),
						Instancio.of(ExecutionConfiguration.class)
								.set(field(ExecutionConfiguration::getTasksPerSecond), 100)
								.create()
				).create();
	}

	private void executeWithTimeout(final Job job) {
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> jobExecutorService.execute(job));
	}
}

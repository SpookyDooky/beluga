package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobFinishedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.event.task.TaskCompletedEvent;
import com.beluga.execution.event.task.TaskFailedEvent;
import com.beluga.execution.model.job.ExecutionConfiguration;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.model.task.ClaimedTask;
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
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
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
	private ArgumentCaptor<JobFinishedEvent> jobFinishedEventArgumentCaptor;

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
		final TaskCompletedEvent taskCompletedEvent = mock();
		when(taskCompletedEvent.getJobId()).thenReturn(job.getId());

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(task);
		doAnswer(invocation -> {
			jobExecutorService.onTaskCompletedEvent(taskCompletedEvent);
			return null;
		}).when(worker).execute(task);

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
	void shouldPublishJobFinishedEventWhenNoTaskIsPlanned() {
		final Job job = createJob();
		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.empty());

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(jobFinishedEventArgumentCaptor.capture());
		final JobFinishedEvent jobFinishedEvent = jobFinishedEventArgumentCaptor.getValue();

		assertEquals(job.getJobDefinitionId(), jobFinishedEvent.getJobDefinitionId());
		assertEquals(job.getId(), jobFinishedEvent.getJobExecutionId());
	}

	@Test
	void shouldPublishJobFinishedEventWhenAllTasksAreDone() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task task = mock();
		final TaskFailedEvent taskFailedEvent = mock();
		when(taskFailedEvent.getJobId()).thenReturn(job.getId());

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(task);
		doAnswer(invocation -> {
			jobExecutorService.onTaskFailedEvent(taskFailedEvent);
			return null;
		}).when(worker).execute(task);

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldPublishJobFinishedEventOnlyAfterRunningTasksHaveFinished() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task runningTask = mock();
		final TaskCompletedEvent taskCompletedEvent = mock();
		when(taskCompletedEvent.getJobId()).thenReturn(job.getId());

		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(runningTask);

		new Thread(() -> jobExecutorService.execute(job)).start();
		// The run has dispatched runningTask, found no more planned tasks and is now waiting for runningTask to finish.
		verify(taskExecutionService, timeout(5_000).times(2)).claimNextPlannedTask(job.getId());
		verify(applicationEventPublisher, after(500).never()).publishEvent(any(JobFinishedEvent.class));

		jobExecutorService.onTaskCompletedEvent(taskCompletedEvent);
		verify(applicationEventPublisher, timeout(5_000)).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldKeepTaskCountOfRunStartedWhileThePreviousRunReportsItFinished() {
		final Job job = createJob();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		final Task task = mock();
		final TaskCompletedEvent taskCompletedEvent = mock();
		when(taskCompletedEvent.getJobId()).thenReturn(job.getId());

		// The first run finds no tasks, the second run (a resume) claims one.
		when(taskExecutionService.claimNextPlannedTask(job.getId())).thenReturn(Optional.empty(), Optional.of(claimedTask), Optional.empty());
		when(taskMapper.map(job, claimedTask)).thenReturn(task);
		// While the first run reports it finished, which can make the execution PAUSED, a resume starts the second run.
		final AtomicBoolean resumed = new AtomicBoolean(false);
		doAnswer(invocation -> {
			if (invocation.getArgument(0) instanceof JobFinishedEvent && !resumed.getAndSet(true)) {
				new Thread(() -> jobExecutorService.execute(job)).start();
				verify(worker, timeout(5_000)).execute(task);
			}
			return null;
		}).when(applicationEventPublisher).publishEvent(any(ApplicationEvent.class));

		executeWithTimeout(job);

		jobExecutorService.onTaskCompletedEvent(taskCompletedEvent);
		verify(applicationEventPublisher, timeout(5_000).times(2)).publishEvent(any(JobFinishedEvent.class));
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

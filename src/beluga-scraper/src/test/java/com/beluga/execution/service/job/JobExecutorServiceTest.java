package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobFinishedEvent;
import com.beluga.execution.event.job.JobInterruptedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.event.task.TaskCompletedEvent;
import com.beluga.execution.model.job.ExecutionConfiguration;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.service.task.JobTaskQueue;
import com.beluga.execution.service.worker.Worker;
import com.beluga.logging.ContextLogger;
import com.beluga.service.task.TaskExecutionService;
import com.google.common.util.concurrent.RateLimiter;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static com.beluga.execution.model.task.TaskStatus.PAUSED;
import static com.beluga.execution.model.task.TaskStatus.STOPPED;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobExecutorServiceTest {
	
	@Mock
	private ContextLogger logger;
	@Mock
	private JobTaskQueue jobTaskQueue;
	@Mock
	private ApplicationEventPublisher applicationEventPublisher;
	@Mock
	private TaskExecutionService taskExecutionService;
	@Mock
	private Worker worker;

	@InjectMocks
	private JobExecutorService jobExecutorService;
	
	@Captor
	private ArgumentCaptor<RateLimiter> rateLimiterArgumentCaptor;
	@Captor
	private ArgumentCaptor<JobStartedEvent> jobStartedEventArgumentCaptor;
	@Captor
	private ArgumentCaptor<JobInterruptedEvent> jobInterruptedEventArgumentCaptor;
	
	@Test
	void shouldEnqueueJob() {
		final Job job = createJob();
		final List<Task> tasks = new ArrayList<>(job.getTasks());

		jobExecutorService.enqueue(job);

		assertTrue(job.getTasks().isEmpty());
		tasks.forEach(task -> {
			verify(jobTaskQueue).offerTask(task);
		});
	}

	@Test
	void shouldStartJob() throws Exception {
		final Job job = spy(
				Instancio.of(Job.class)
						.set(
								field(Job::getExecutionConfiguration),
								Instancio.of(ExecutionConfiguration.class)
										.set(field(ExecutionConfiguration::getTasksPerSecond), 1)
										.create()
						).create()
		);

		final Task mockedTask = mock();
		when(jobTaskQueue.pollTask(job.getId())).thenReturn(Optional.of(mockedTask));
		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(false, true);

		jobExecutorService.enqueue(job);
		new Thread(() -> jobExecutorService.execute(job)).start();
		Thread.sleep(750);
		
		verify(applicationEventPublisher).publishEvent(jobStartedEventArgumentCaptor.capture());
		final JobStartedEvent jobStartedEvent = jobStartedEventArgumentCaptor.getValue();
		
		assertEquals(job.getJobDefinitionId(), jobStartedEvent.getJobDefinitionId());
		assertEquals(job.getId(), jobStartedEvent.getJobExecutionId());

		verify(worker).execute(mockedTask);
	}

	@Test
	void shouldThrowWhenExecutingJobThatWasNotEnqueued() {
		final Job job = createJob();

		assertThrows(IllegalStateException.class, () -> jobExecutorService.execute(job));
	}

	@Test
	void shouldNotRunJobThatWasPausedBeforeItStarted() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);
		jobExecutorService.pause(job.getId());

		executeWithTimeout(job);

		verify(applicationEventPublisher, never()).publishEvent(any(JobStartedEvent.class));
		verifyNoInteractions(worker);
	}

	@Test
	void shouldPublishJobInterruptedEventForJobThatWasPausedBeforeItStarted() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);
		jobExecutorService.pause(job.getId());

		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(jobInterruptedEventArgumentCaptor.capture());
		final JobInterruptedEvent jobInterruptedEvent = jobInterruptedEventArgumentCaptor.getValue();

		assertEquals(job.getJobDefinitionId(), jobInterruptedEvent.getJobDefinitionId());
		assertEquals(job.getId(), jobInterruptedEvent.getJobExecutionId());
	}

	@Test
	void shouldNotRunJobThatWasStoppedBeforeItStarted() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);
		jobExecutorService.stop(job.getId());

		executeWithTimeout(job);

		verify(applicationEventPublisher, never()).publishEvent(any(JobStartedEvent.class));
		verifyNoInteractions(worker);
	}

	@Test
	void shouldPublishJobFinishedEventForRunAfterPauseBeforeStart() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);
		jobExecutorService.pause(job.getId());
		executeWithTimeout(job);

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(true);
		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldDiscardJob() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);

		jobExecutorService.discard(job.getId());

		verify(jobTaskQueue).clearTasks(job.getId());
		assertThrows(IllegalStateException.class, () -> jobExecutorService.execute(job));
	}

	@Test
	void shouldPublishJobFinishedEventForRunAfterDiscardOfInterruptedJob() {
		final Job job = createJob();
		jobExecutorService.enqueue(job);
		jobExecutorService.pause(job.getId());
		jobExecutorService.discard(job.getId());

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(true);
		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}
	
	@Test
	void shouldStopJob() {
		final Long jobId = 123L;
		final Collection<Task> tasks = List.of(Instancio.create(Task.class));
		when(jobTaskQueue.clearTasks(jobId)).thenReturn(Optional.of(tasks));
		
		jobExecutorService.stop(jobId);
		
		tasks.forEach(task -> {
			verify(taskExecutionService).setStatusById(task.getId(), STOPPED);
		});
	}
	
	@Test
	void shouldPauseJob() {
		final Long jobId = 123L;
		final Collection<Task> tasks = List.of(Instancio.create(Task.class));
		when(jobTaskQueue.clearTasks(jobId)).thenReturn(Optional.of(tasks));
		
		jobExecutorService.pause(jobId);
		
		tasks.forEach(task -> {
			verify(taskExecutionService).setStatusById(task.getId(), PAUSED);
		});
	}

	@Test
	void shouldNotFailWhenStoppingJobWithoutQueue() {
		final Long jobId = 123L;
		when(jobTaskQueue.clearTasks(jobId)).thenReturn(Optional.empty());

		jobExecutorService.stop(jobId);

		verifyNoInteractions(taskExecutionService);
	}

	@Test
	void shouldNotFailWhenPausingJobWithoutQueue() {
		final Long jobId = 123L;
		when(jobTaskQueue.clearTasks(jobId)).thenReturn(Optional.empty());

		jobExecutorService.pause(jobId);

		verifyNoInteractions(taskExecutionService);
	}

	@Test
	void shouldPublishJobFinishedEventWhenAllTasksAreDone() {
		final Job job = createJob();
		final Task task = mock();
		final TaskCompletedEvent taskCompletedEvent = mock();
		when(taskCompletedEvent.getJobId()).thenReturn(job.getId());

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(false, true);
		when(jobTaskQueue.pollTask(job.getId())).thenReturn(Optional.of(task));
		doAnswer(invocation -> {
			jobExecutorService.onTaskCompletedEvent(taskCompletedEvent);
			return null;
		}).when(worker).execute(task);

		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldNotWaitForTaskWhenQueueWasClearedBeforePolling() {
		final Job job = createJob();
		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(false, true);
		when(jobTaskQueue.pollTask(job.getId())).thenReturn(Optional.empty());

		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verifyNoInteractions(worker);
	}

	@Test
	void shouldNotPublishJobFinishedEventWhenJobIsPaused() {
		final Job job = createJob();
		interruptDuringNextRun(job, () -> jobExecutorService.pause(job.getId()));

		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher, never()).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldNotPublishJobFinishedEventWhenJobIsStopped() {
		final Job job = createJob();
		interruptDuringNextRun(job, () -> jobExecutorService.stop(job.getId()));

		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher, never()).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldPublishJobFinishedEventForRunAfterPause() {
		final Job job = createJob();
		interruptDuringNextRun(job, () -> jobExecutorService.pause(job.getId()));
		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(true);
		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldPublishJobFinishedEventWhenPauseHappenedWhileJobWasNotRunning() {
		final Job job = createJob();
		when(jobTaskQueue.clearTasks(job.getId())).thenReturn(Optional.of(List.of()));
		jobExecutorService.pause(job.getId());

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(true);
		jobExecutorService.enqueue(job);
		executeWithTimeout(job);

		verify(applicationEventPublisher).publishEvent(any(JobFinishedEvent.class));
	}

	@Test
	void shouldPublishJobInterruptedEventOnlyAfterRunningTasksOfPausedJobHaveFinished() {
		final Job job = createJob();
		final Task runningTask = mock();
		final TaskCompletedEvent taskCompletedEvent = mock();
		when(taskCompletedEvent.getJobId()).thenReturn(job.getId());

		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(false, true);
		when(jobTaskQueue.pollTask(job.getId())).thenReturn(Optional.of(runningTask));

		jobExecutorService.enqueue(job);
		new Thread(() -> jobExecutorService.execute(job)).start();
		// The run has dispatched runningTask and is now waiting for it to finish.
		verify(jobTaskQueue, timeout(5_000).times(2)).isQueueEmpty(job.getId());

		jobExecutorService.pause(job.getId());
		verify(applicationEventPublisher, after(500).never()).publishEvent(any(JobInterruptedEvent.class));

		jobExecutorService.onTaskCompletedEvent(taskCompletedEvent);
		verify(applicationEventPublisher, timeout(5_000)).publishEvent(any(JobInterruptedEvent.class));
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

	/**
	 * Makes the next poll of the queue behave as if the {@link Job} gets interrupted right before that poll happens.
	 */
	private void interruptDuringNextRun(final Job job,
	                                    final Runnable interruption) {
		when(jobTaskQueue.clearTasks(job.getId())).thenReturn(Optional.of(List.of()));
		when(jobTaskQueue.isQueueEmpty(job.getId())).thenReturn(false, true);
		when(jobTaskQueue.pollTask(job.getId())).thenAnswer(invocation -> {
			interruption.run();
			return Optional.empty();
		});
	}

	private void executeWithTimeout(final Job job) {
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> jobExecutorService.execute(job));
	}
}
package com.beluga.execution.service.job;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.job.JobService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static com.beluga.model.job_definition.JobStatus.PAUSING;
import static com.beluga.model.job_definition.JobStatus.PLANNED;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobSchedulerTest {

	@Mock
	private JobExecutionService jobExecutionService;
	@Mock
	private JobService jobService;
	@Mock
	private JobExecutorService jobExecutorService;

	@InjectMocks
	private JobScheduler jobScheduler;

	@Test
	void shouldStartOutstandingJobs() {
		final JobExecution firstJobExecution = mock();
		final JobExecution secondJobExecution = mock();
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of());
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of(firstJobExecution, secondJobExecution));

		final Job firstJob = mock();
		final Job secondJob = mock();
		when(jobService.createActiveJob(firstJobExecution)).thenReturn(firstJob);
		when(jobService.createActiveJob(secondJobExecution)).thenReturn(secondJob);

		jobScheduler.startOutstandingJobs();

		final InOrder inOrder = inOrder(jobExecutorService);
		inOrder.verify(jobExecutorService).enqueue(firstJob);
		inOrder.verify(jobExecutorService).execute(firstJob);
		inOrder.verify(jobExecutorService).enqueue(secondJob);
		inOrder.verify(jobExecutorService).execute(secondJob);
	}

	@Test
	void shouldNotStartAnythingWithoutOutstandingJobs() {
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of());
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of());

		jobScheduler.startOutstandingJobs();

		verifyNoInteractions(jobService, jobExecutorService);
	}

	@Test
	void shouldPausePausingJobsAndTheirInterruptedTasks() {
		final TaskExecution interruptedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.ACTIVE)
				.create();
		final TaskExecution completedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.COMPLETED)
				.create();
		final JobExecution pausingJobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.set(field(JobExecution::getTasks), List.of(
						interruptedTask,
						completedTask
				))
				.create();
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of(pausingJobExecution));
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of());

		jobScheduler.startOutstandingJobs();

		assertEquals(PAUSED, pausingJobExecution.getStatus());
		assertEquals(TaskStatus.PAUSED, interruptedTask.getStatus());
		assertEquals(TaskStatus.COMPLETED, completedTask.getStatus());
		verifyNoInteractions(jobService, jobExecutorService);
	}
}

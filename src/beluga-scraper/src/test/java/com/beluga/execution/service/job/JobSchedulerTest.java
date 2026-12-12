package com.beluga.execution.service.job;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.job.JobService;
import com.beluga.service.task.TaskExecutionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static com.beluga.model.job_definition.JobStatus.PAUSING;
import static com.beluga.model.job_definition.JobStatus.PLANNED;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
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
	@Mock
	private TaskExecutionService taskExecutionService;

	@InjectMocks
	private JobScheduler jobScheduler;

	@Captor
	private ArgumentCaptor<TransactionSynchronization> transactionSynchronizationArgumentCaptor;

	@Test
	void shouldStartOutstandingJobsAfterCommit() {
		final JobExecution firstJobExecution = mock();
		final JobExecution secondJobExecution = mock();
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of());
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of(firstJobExecution, secondJobExecution));

		final Job firstJob = mock();
		final Job secondJob = mock();
		when(jobService.createJob(firstJobExecution)).thenReturn(firstJob);
		when(jobService.createJob(secondJobExecution)).thenReturn(secondJob);

		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			jobScheduler.startOutstandingJobs();

			verifyNoInteractions(jobExecutorService);

			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();

			transactionSynchronization.afterCommit();

			final InOrder inOrder = inOrder(jobExecutorService);
			inOrder.verify(jobExecutorService).execute(firstJob);
			inOrder.verify(jobExecutorService).execute(secondJob);
		}
	}

	@Test
	void shouldPlanInterruptedTasksOfOutstandingJobsAgain() {
		final JobExecution jobExecution = Instancio.create(JobExecution.class);
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of());
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of(jobExecution));

		try (final MockedStatic<TransactionSynchronizationManager> ignored = mockStatic(TransactionSynchronizationManager.class)) {
			jobScheduler.startOutstandingJobs();
		}

		verify(taskExecutionService).setStatusByJobExecutionId(jobExecution.getId(), List.of(TaskStatus.ACTIVE), TaskStatus.PLANNED);
	}

	@Test
	void shouldNotStartAnythingWithoutOutstandingJobs() {
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of());
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of());

		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			jobScheduler.startOutstandingJobs();

			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			transactionSynchronizationArgumentCaptor.getValue().afterCommit();
		}

		verifyNoInteractions(jobService, jobExecutorService, taskExecutionService);
	}

	@Test
	void shouldPausePausingJobs() {
		final JobExecution pausingJobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.create();
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of(pausingJobExecution));
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of());

		try (final MockedStatic<TransactionSynchronizationManager> ignored = mockStatic(TransactionSynchronizationManager.class)) {
			jobScheduler.startOutstandingJobs();
		}

		assertEquals(PAUSED, pausingJobExecution.getStatus());
		verify(jobService, never()).createJob(pausingJobExecution);
	}

	@Test
	void shouldPauseInterruptedTasksOfPausingJobs() {
		final JobExecution pausingJobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.create();
		when(jobExecutionService.findAllByStatus(List.of(PAUSING))).thenReturn(List.of(pausingJobExecution));
		when(jobExecutionService.findAllByStatus(List.of(PLANNED, ACTIVE))).thenReturn(List.of());

		try (final MockedStatic<TransactionSynchronizationManager> ignored = mockStatic(TransactionSynchronizationManager.class)) {
			jobScheduler.startOutstandingJobs();
		}

		verify(taskExecutionService).setStatusByJobExecutionId(pausingJobExecution.getId(), List.of(TaskStatus.ACTIVE), TaskStatus.PAUSED);
	}
}

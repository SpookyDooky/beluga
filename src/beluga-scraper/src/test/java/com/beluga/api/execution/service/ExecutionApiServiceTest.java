package com.beluga.api.execution.service;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadJobExecutionWithTasksDto;
import com.beluga.api.execution.mapper.ReadJobExecutionMapper;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.execution.service.job.JobExecutorService;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.service.exception.JobAlreadyRunningException;
import com.beluga.service.job.JobDefinitionService;
import com.beluga.service.job.JobService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

import static com.beluga.model.job_definition.JobStatus.*;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExecutionApiServiceTest {
	
	@Mock
	private JobDefinitionService jobDefinitionService;
	@Mock
	private JobService jobService;
	@Mock
	private JobExecutorService jobExecutorService;
	@Mock
	private ReadJobExecutionMapper readJobExecutionMapper;
	
	@InjectMocks
	private ExecutionApiService executionApiService;
	
	@Captor
	private ArgumentCaptor<TransactionSynchronization> transactionSynchronizationArgumentCaptor;
	
	@Test
	void shouldStart() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.findRunningExecution()).thenReturn(Optional.empty());
		
		final Job job = Instancio.create(Job.class);
		when(jobService.createJobByJobDefinitionId(jobDefinitionId)).thenReturn(job);
		
		final JobExecution jobExecution = mock();
		when(jobDefinition.getExecutionById(job.getId())).thenReturn(jobExecution);
		final ReadJobExecutionDto expected = mock();
		when(readJobExecutionMapper.map(jobExecution)).thenReturn(expected);
		
		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			final ReadJobExecutionDto result = executionApiService.start(jobDefinitionId);
			
			assertSame(expected, result);
			verify(jobExecutorService).enqueue(job);
			verify(jobExecutorService, never()).execute(job);
			
			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();
			
			transactionSynchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
			verify(jobExecutorService).execute(job);
		}
	}
	
	@Test
	void shouldDiscardStartedJobWhenTransactionRollsBack() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.findRunningExecution()).thenReturn(Optional.empty());
		
		final Job job = Instancio.create(Job.class);
		when(jobService.createJobByJobDefinitionId(jobDefinitionId)).thenReturn(job);
		
		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			executionApiService.start(jobDefinitionId);
			
			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();
			
			transactionSynchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
			verify(jobExecutorService).discard(job.getId());
			verify(jobExecutorService, never()).execute(job);
		}
	}
	
	@Test
	void shouldNotStartJobThatIsAlreadyRunning() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution runningExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobDefinition.findRunningExecution()).thenReturn(Optional.of(runningExecution));
		
		assertThrows(JobAlreadyRunningException.class, () -> executionApiService.start(jobDefinitionId));
		
		verifyNoInteractions(jobService, jobExecutorService);
	}
	
	@Test
	void shouldPause() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		executionApiService.pause(jobDefinitionId, jobExecution.getId());
		
		assertEquals(PAUSING, jobExecution.getStatus());
		verify(jobDefinitionService).save(jobDefinition);
		verify(jobExecutorService).pause(jobExecution.getId());
	}
	
	@Test
	void shouldNotPauseStoppedExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), STOPPED)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.pause(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(STOPPED, jobExecution.getStatus());
		verify(jobDefinitionService, never()).save(any());
		verifyNoInteractions(jobExecutorService);
	}
	
	@Test
	void shouldNotPauseExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.getExecutionById(jobExecutionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.pause(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(jobExecutorService);
	}
	
	@Test
	void shouldStop() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		executionApiService.stop(jobDefinitionId, jobExecution.getId());
		
		assertEquals(STOPPED, jobExecution.getStatus());
		verify(jobDefinitionService).save(jobDefinition);
		verify(jobExecutorService).stop(jobExecution.getId());
	}
	
	@Test
	void shouldStopPausedTasksWhenStoppingPausedExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final TaskExecution pausedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.PAUSED)
				.create();
		final TaskExecution completedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.COMPLETED)
				.create();
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSED)
				.set(field(JobExecution::getTasks), List.of(
						pausedTask,
						completedTask
				))
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		executionApiService.stop(jobDefinitionId, jobExecution.getId());
		
		assertEquals(STOPPED, jobExecution.getStatus());
		assertEquals(TaskStatus.STOPPED, pausedTask.getStatus());
		assertEquals(TaskStatus.COMPLETED, completedTask.getStatus());
		verify(jobDefinitionService).save(jobDefinition);
	}
	
	@Test
	void shouldStopPausedTasksWhenStoppingPausingExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final TaskExecution pausedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.PAUSED)
				.create();
		final TaskExecution completedTask = Instancio.of(TaskExecution.class)
				.set(field(TaskExecution::getStatus), TaskStatus.COMPLETED)
				.create();
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.set(field(JobExecution::getTasks), List.of(
						pausedTask,
						completedTask
				))
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		executionApiService.stop(jobDefinitionId, jobExecution.getId());
		
		assertEquals(STOPPED, jobExecution.getStatus());
		assertEquals(TaskStatus.STOPPED, pausedTask.getStatus());
		assertEquals(TaskStatus.COMPLETED, completedTask.getStatus());
		verify(jobDefinitionService).save(jobDefinition);
	}
	
	@Test
	void shouldNotStopCompletedExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), COMPLETED)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.stop(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(COMPLETED, jobExecution.getStatus());
		verify(jobDefinitionService, never()).save(any());
		verifyNoInteractions(jobExecutorService);
	}
	
	@Test
	void shouldNotStopExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.getExecutionById(jobExecutionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.stop(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(jobExecutorService);
	}
	
	@Test
	void shouldResume() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSED)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		final Job job = Instancio.create(Job.class);
		when(jobService.createResumedJob(jobExecution)).thenReturn(job);
		
		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			executionApiService.resume(jobDefinitionId, jobExecution.getId());
			
			assertEquals(ACTIVE, jobExecution.getStatus());
			verify(jobDefinitionService).save(jobDefinition);
			verify(jobExecutorService).enqueue(job);
			verify(jobExecutorService, never()).execute(job);
			
			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();
			
			transactionSynchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
			verify(jobExecutorService).execute(job);
		}
	}
	
	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			mode = EXCLUDE,
			names = {
					"PAUSED"
			}
	)
	void shouldNotResumeExecutionThatIsNotPaused(final JobStatus status) {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();
		when(jobDefinition.getExecutionById(jobExecution.getId())).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.resume(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(status, jobExecution.getStatus());
		verifyNoInteractions(jobService, jobExecutorService);
	}
	
	@Test
	void shouldNotResumeExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.getExecutionById(jobExecutionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.resume(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(jobService, jobExecutorService);
	}
	
	@Test
	void shouldGetLatestJobExecution() {
		final JobDefinition jobDefinition = Instancio.create(JobDefinition.class);
		when(jobDefinitionService.getById(jobDefinition.getId())).thenReturn(jobDefinition);
		
		final ReadJobExecutionDto expected = mock();
		when(readJobExecutionMapper.map(jobDefinition.getMostRecentExecution().get())).thenReturn(expected);
		
		final ReadJobExecutionDto result = executionApiService.getLatestJobExecution(jobDefinition.getId())
				.get();
		
		assertSame(expected, result);
	}
	
	@Test
	void shouldNotGetLatestJobExecutionIfNoExecutionPresent() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getById(jobDefinitionId)).thenReturn(jobDefinition);
		when(jobDefinition.getMostRecentExecution()).thenReturn(Optional.empty());
		
		final Optional<ReadJobExecutionDto> result = executionApiService.getLatestJobExecution(jobDefinitionId);
		
		assertTrue(result.isEmpty());
	}
	
	@Test
	void shouldGetExecutions() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getById(jobDefinitionId)).thenReturn(jobDefinition);
		
		final JobExecution jobExecution = mock();
		final ReadJobExecutionDto readJobExecutionDto = mock();
		when(readJobExecutionMapper.map(jobExecution)).thenReturn(readJobExecutionDto);
		when(jobDefinition.getExecutions()).thenReturn(List.of(jobExecution));
		
		final List<ReadJobExecutionDto> result = executionApiService.getExecutions(jobDefinitionId);
		
		assertEquals(1, result.size());
		assertTrue(result.contains(readJobExecutionDto));
	}
	
	@Test
	void shouldGetExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getById(jobDefinitionId)).thenReturn(jobDefinition);
		
		final Long jobExecutionId = 123L;
		final JobExecution jobExecution = mock();
		when(jobDefinition.findExecutionById(jobExecutionId)).thenReturn(Optional.of(jobExecution));
		
		final ReadJobExecutionWithTasksDto expected = mock();
		when(readJobExecutionMapper.mapWithTasks(jobExecution)).thenReturn(expected);
		
		final ReadJobExecutionWithTasksDto result = executionApiService.getExecution(jobDefinitionId, jobExecutionId)
				.get();
		
		assertSame(expected, result);
	}
	
	@Test
	void shouldNotGetExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getById(jobDefinitionId)).thenReturn(jobDefinition);
		
		final Long jobExecutionId = 123L;
		when(jobDefinition.findExecutionById(jobExecutionId)).thenReturn(Optional.empty());
		
		final Optional<ReadJobExecutionWithTasksDto> result = executionApiService.getExecution(jobDefinitionId, jobExecutionId);
		
		assertTrue(result.isEmpty());
	}
}
package com.beluga.api.execution.service;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.execution.mapper.ReadJobExecutionMapper;
import com.beluga.api.execution.mapper.ReadTaskExecutionMapper;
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
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.job.JobService;
import com.beluga.service.task.TaskExecutionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
	private JobExecutionService jobExecutionService;
	@Mock
	private JobService jobService;
	@Mock
	private JobExecutorService jobExecutorService;
	@Mock
	private TaskExecutionService taskExecutionService;
	@Mock
	private ReadJobExecutionMapper readJobExecutionMapper;
	@Mock
	private ReadTaskExecutionMapper readTaskExecutionMapper;

	@InjectMocks
	private ExecutionApiService executionApiService;
	
	@Captor
	private ArgumentCaptor<TransactionSynchronization> transactionSynchronizationArgumentCaptor;
	@Captor
	private ArgumentCaptor<Pageable> pageableArgumentCaptor;
	
	@Test
	void shouldStart() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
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
			verify(jobExecutorService, never()).execute(job);
			
			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();
			
			transactionSynchronization.afterCommit();
			verify(jobExecutorService).execute(job);
		}
	}
	
	@Test
	void shouldNotStartJobThatIsAlreadyRunning() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId)).thenReturn(jobDefinition);
		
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
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		executionApiService.pause(jobDefinitionId, jobExecution.getId());
		
		assertEquals(PAUSING, jobExecution.getStatus());
		verify(jobDefinitionService).getAndLockByIdForUpdate(jobDefinitionId);
		verify(jobExecutionService).save(jobExecution);
		verify(taskExecutionService).setStatusByJobExecutionId(jobExecution.getId(), List.of(TaskStatus.PLANNED), TaskStatus.PAUSED);
	}
	
	@Test
	void shouldNotPauseStoppedExecution() {
		final Long jobDefinitionId = 123L;
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), STOPPED)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.pause(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(STOPPED, jobExecution.getStatus());
		verify(jobExecutionService, never()).save(any());
		verifyNoInteractions(taskExecutionService);
	}
	
	@Test
	void shouldNotPauseExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.pause(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(taskExecutionService);
	}
	
	@Test
	void shouldStop() {
		final Long jobDefinitionId = 123L;
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		executionApiService.stop(jobDefinitionId, jobExecution.getId());
		
		assertEquals(STOPPED, jobExecution.getStatus());
		verify(jobDefinitionService).getAndLockByIdForUpdate(jobDefinitionId);
		verify(jobExecutionService).save(jobExecution);
		verify(taskExecutionService).setStatusByJobExecutionId(
				jobExecution.getId(),
				List.of(TaskStatus.PLANNED, TaskStatus.PAUSED),
				TaskStatus.STOPPED
		);
	}
	
	@Test
	void shouldNotStopCompletedExecution() {
		final Long jobDefinitionId = 123L;
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), COMPLETED)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.stop(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(COMPLETED, jobExecution.getStatus());
		verify(jobExecutionService, never()).save(any());
		verifyNoInteractions(taskExecutionService);
	}
	
	@Test
	void shouldNotStopExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.stop(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(taskExecutionService);
	}
	
	@Test
	void shouldResume() {
		final Long jobDefinitionId = 123L;
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSED)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		final Job job = Instancio.create(Job.class);
		when(jobService.createJob(jobExecution)).thenReturn(job);
		
		try (final MockedStatic<TransactionSynchronizationManager> transactionSynchronizationManagerMockedStatic = mockStatic(TransactionSynchronizationManager.class)) {
			executionApiService.resume(jobDefinitionId, jobExecution.getId());
			
			assertEquals(ACTIVE, jobExecution.getStatus());
			verify(jobDefinitionService).getAndLockByIdForUpdate(jobDefinitionId);
			verify(jobExecutionService).save(jobExecution);
			verify(taskExecutionService).setStatusByJobExecutionId(jobExecution.getId(), List.of(TaskStatus.PAUSED), TaskStatus.PLANNED);
			verify(jobExecutorService, never()).execute(job);
			
			transactionSynchronizationManagerMockedStatic.verify(() -> TransactionSynchronizationManager.registerSynchronization(transactionSynchronizationArgumentCaptor.capture()));
			final TransactionSynchronization transactionSynchronization = transactionSynchronizationArgumentCaptor.getValue();
			
			transactionSynchronization.afterCommit();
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
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		assertThrows(InvalidJobStatusTransitionException.class, () -> executionApiService.resume(jobDefinitionId, jobExecution.getId()));
		
		assertEquals(status, jobExecution.getStatus());
		verifyNoInteractions(jobService, jobExecutorService, taskExecutionService);
	}
	
	@Test
	void shouldNotResumeExecutionThatDoesNotBelongToJob() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 321L;
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenThrow(JobExecutionNotFoundException.class);
		
		assertThrows(JobExecutionNotFoundException.class, () -> executionApiService.resume(jobDefinitionId, jobExecutionId));
		
		verifyNoInteractions(jobService, jobExecutorService, taskExecutionService);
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
		final Long jobExecutionId = 123L;
		final JobExecution jobExecution = mock();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(jobExecution);
		
		final ReadJobExecutionDto expected = mock();
		when(readJobExecutionMapper.map(jobExecution)).thenReturn(expected);
		
		final ReadJobExecutionDto result = executionApiService.getExecution(jobDefinitionId, jobExecutionId);
		
		assertSame(expected, result);
	}

	@Test
	void shouldGetTaskExecutions() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final int page = 2;
		final int pageSize = 10;

		final JobExecution jobExecution = mock();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(jobExecution);

		final TaskExecution taskExecution = mock();
		final Page<TaskExecution> taskExecutionPage = new PageImpl<>(List.of(taskExecution));
		when(taskExecutionService.findByJobExecutionPaged(
				eq(jobExecution),
				pageableArgumentCaptor.capture()
		)).thenReturn(taskExecutionPage);

		final ReadTaskExecutionDto readTaskExecutionDto = mock();
		when(readTaskExecutionMapper.map(taskExecution)).thenReturn(readTaskExecutionDto);

		final Page<ReadTaskExecutionDto> result = executionApiService.getTaskExecutions(
				jobDefinitionId,
				jobExecutionId,
				page,
				pageSize
		);

		assertEquals(List.of(readTaskExecutionDto), result.getContent());

		final Pageable pageable = pageableArgumentCaptor.getValue();
		assertEquals(page, pageable.getPageNumber());
		assertEquals(pageSize, pageable.getPageSize());
		assertEquals(Sort.by("id"), pageable.getSort());
	}
}
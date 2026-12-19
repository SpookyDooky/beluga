package com.beluga.service.task;

import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.result.ResultFile;
import com.beluga.persistence.repository.TaskExecutionRepository;
import jakarta.persistence.EntityNotFoundException;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static com.beluga.execution.model.task.TaskStatus.ACTIVE;
import static com.beluga.execution.model.task.TaskStatus.PAUSED;
import static com.beluga.execution.model.task.TaskStatus.PLANNED;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskExecutionServiceTest {
	
	@Mock
	private TaskExecutionRepository taskExecutionRepository;
	
	@InjectMocks
	private TaskExecutionService taskExecutionService;
	
	@Test
	void shouldFindById() {
		final Long id = 123L;
		final TaskExecution taskExecution = mock();
		when(taskExecutionRepository.findById(id)).thenReturn(Optional.of(taskExecution));
		
		final TaskExecution result = taskExecutionService.findById(id)
				.get();
		
		assertSame(taskExecution, result);
	}
	
	@Test
	void shouldNotFindById() {
		final Long id = 123L;
		when(taskExecutionRepository.findById(id)).thenReturn(Optional.empty());
		
		assertTrue(taskExecutionService.findById(id).isEmpty());
	}
	
	@Test
	void shouldGetById() {
		final Long id = 123L;
		final TaskExecution taskExecution = mock();
		when(taskExecutionRepository.findById(id)).thenReturn(Optional.of(taskExecution));
		
		final TaskExecution result = taskExecutionService.getById(id);
		
		assertSame(taskExecution, result);
	}
	
	@Test
	void shouldThrowEntityNotFoundExceptionGetById() {
		assertThrows(EntityNotFoundException.class, () -> {
			taskExecutionService.getById(123L);
		});
	}
	
	@Test
	void shouldSave() {
		final TaskExecution taskExecution = mock();
		when(taskExecutionRepository.save(taskExecution)).thenReturn(taskExecution);
		
		final TaskExecution result = taskExecutionService.save(taskExecution);
		
		assertSame(taskExecution, result);
	}
	
	@Test
	void shouldAddResultFile() {
		final Long id = 123L;
		final TaskExecution taskExecution = mock();
		when(taskExecutionRepository.findById(id)).thenReturn(Optional.of(taskExecution));
		
		final ResultFile resultFile = mock();
		
		taskExecutionService.addResultFile(id, resultFile);
		
		verify(taskExecution).addResultFile(resultFile);
		verify(taskExecutionRepository).save(taskExecution);
	}
	
	@Test
	void shouldSaveAll() {
		final List<TaskExecution> taskExecutions = mock();
		when(taskExecutionRepository.saveAll(taskExecutions)).thenReturn(taskExecutions);
		
		final List<TaskExecution> result = taskExecutionService.saveAll(taskExecutions);
		
		assertSame(taskExecutions, result);
	}

	@Test
	void shouldCreatePlannedTasks() {
		final Long jobExecutionId = 123L;
		final Long jobDefinitionId = 321L;
		when(taskExecutionRepository.insertPlannedTasksForActiveTaskDefinitions(jobExecutionId, jobDefinitionId)).thenReturn(5);

		final int result = taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId);

		assertEquals(5, result);
	}

	@Test
	void shouldClaimNextPlannedTask() {
		final Long jobExecutionId = 123L;
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);
		when(taskExecutionRepository.findAndLockIdsToClaim(jobExecutionId, PLANNED, Limit.of(1))).thenReturn(List.of(claimedTask.id()));
		when(taskExecutionRepository.findClaimedTaskById(claimedTask.id())).thenReturn(claimedTask);

		final ClaimedTask result = taskExecutionService.claimNextPlannedTask(jobExecutionId)
				.get();

		assertSame(claimedTask, result);
		verify(taskExecutionRepository).updateStatusById(claimedTask.id(), ACTIVE);
	}

	@Test
	void shouldNotClaimTaskWhenNoPlannedTaskIsLeft() {
		final Long jobExecutionId = 123L;
		when(taskExecutionRepository.findAndLockIdsToClaim(jobExecutionId, PLANNED, Limit.of(1))).thenReturn(List.of());

		final Optional<ClaimedTask> result = taskExecutionService.claimNextPlannedTask(jobExecutionId);

		assertTrue(result.isEmpty());
		verify(taskExecutionRepository, never()).updateStatusById(any(), any());
	}

	@Test
	void shouldClaimNextPlannedTasks() {
		final Long jobExecutionId = 123L;
		final List<ClaimedTask> claimedTasks = Instancio.ofList(ClaimedTask.class)
				.size(3)
				.create();
		final List<Long> ids = claimedTasks.stream()
				.map(ClaimedTask::id)
				.toList();

		when(taskExecutionRepository.findAndLockIdsToClaim(jobExecutionId, PLANNED, Limit.of(5))).thenReturn(ids);
		when(taskExecutionRepository.findClaimedTasksByIdInOrderById(ids)).thenReturn(claimedTasks);

		final List<ClaimedTask> result = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 5);

		assertSame(claimedTasks, result);
		verify(taskExecutionRepository).updateStatusByIdIn(ids, ACTIVE);
	}

	@Test
	void shouldNotClaimTasksWhenNoPlannedTaskIsLeft() {
		final Long jobExecutionId = 123L;
		when(taskExecutionRepository.findAndLockIdsToClaim(jobExecutionId, PLANNED, Limit.of(5))).thenReturn(List.of());

		final List<ClaimedTask> result = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 5);

		assertTrue(result.isEmpty());
		verify(taskExecutionRepository, never()).updateStatusByIdIn(any(), any());
		verify(taskExecutionRepository, never()).findClaimedTasksByIdInOrderById(any());
	}

	@Test
	void shouldThrowIllegalArgumentExceptionWhenMaxTasksIsLessThanOne() {
		assertThrows(IllegalArgumentException.class, () -> taskExecutionService.claimNextPlannedTasks(123L, 0));

		verifyNoInteractions(taskExecutionRepository);
	}

	@Test
	void shouldSetStatusByJobExecutionId() {
		final Long jobExecutionId = 123L;
		final List<TaskStatus> currentStatuses = List.of(PLANNED);

		taskExecutionService.setStatusByJobExecutionId(jobExecutionId, currentStatuses, PAUSED);

		verify(taskExecutionRepository).updateStatusByJobExecutionIdAndStatusIn(jobExecutionId, currentStatuses, PAUSED);
	}

	@Test
	void shouldHaveTasksWithStatus() {
		final Long jobExecutionId = 123L;
		final List<TaskStatus> statuses = List.of(PLANNED);
		when(taskExecutionRepository.existsByJobExecutionIdAndStatusIn(jobExecutionId, statuses)).thenReturn(true);

		assertTrue(taskExecutionService.hasTasksWithStatus(jobExecutionId, statuses));
	}

	@Test
	void shouldNotHaveTasksWithStatus() {
		final Long jobExecutionId = 123L;
		final List<TaskStatus> statuses = List.of(PLANNED);
		when(taskExecutionRepository.existsByJobExecutionIdAndStatusIn(jobExecutionId, statuses)).thenReturn(false);

		assertFalse(taskExecutionService.hasTasksWithStatus(jobExecutionId, statuses));
	}

	@Test
	void shouldCountByStatusAndJobExecutionId() {
		final TaskStatus status = ACTIVE;
		final Long jobExecutionId = 123L;
		when(taskExecutionRepository.countByStatusAndJobExecutionId(status, jobExecutionId)).thenReturn(123);

		final int result = taskExecutionService.countByStatusAndJobExecutionId(status, jobExecutionId);

		assertEquals(123, result);
	}

	@Test
	void shouldFindByJobExecutionPaged() {
		final JobExecution jobExecution = mock();
		final Pageable pageable = mock();
		final Page<TaskExecution> taskExecutionPage = mock();
		when(taskExecutionRepository.findByJobExecution(jobExecution, pageable)).thenReturn(taskExecutionPage);

		final Page<TaskExecution> result = taskExecutionService.findByJobExecutionPaged(jobExecution, pageable);

		assertSame(taskExecutionPage, result);
	}
}
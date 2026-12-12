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

import java.util.List;
import java.util.Optional;

import static com.beluga.execution.model.task.TaskStatus.ACTIVE;
import static com.beluga.execution.model.task.TaskStatus.COMPLETED;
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
	void shouldSetStatusById() {
		final Long id = 123L;
		final TaskExecution taskExecution = mock();
		when(taskExecutionRepository.findById(id)).thenReturn(Optional.of(taskExecution));
		
		final TaskStatus status = COMPLETED;
		taskExecutionService.setStatusById(id, status);
		
		verify(taskExecution).setStatus(status);
		verify(taskExecutionRepository).save(taskExecution);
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
	void shouldFindAllByJobExecutionAndStatus() {
		final JobExecution jobExecution = mock();
		final List<TaskStatus> statuses = List.of();
		final List<TaskExecution> expected = List.of();
		when(taskExecutionRepository.findByJobExecutionAndStatusIn(jobExecution, statuses)).thenReturn(expected);

		final List<TaskExecution> result = taskExecutionService.findAllByJobExecutionAndStatus(jobExecution, statuses);

		assertSame(expected, result);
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
		when(taskExecutionRepository.findIdsToClaim(jobExecutionId, PLANNED, Limit.of(1))).thenReturn(List.of(claimedTask.id()));
		when(taskExecutionRepository.findClaimedTaskById(claimedTask.id())).thenReturn(claimedTask);

		final ClaimedTask result = taskExecutionService.claimNextPlannedTask(jobExecutionId)
				.get();

		assertSame(claimedTask, result);
		verify(taskExecutionRepository).updateStatusById(claimedTask.id(), ACTIVE);
	}

	@Test
	void shouldNotClaimTaskWhenNoPlannedTaskIsLeft() {
		final Long jobExecutionId = 123L;
		when(taskExecutionRepository.findIdsToClaim(jobExecutionId, PLANNED, Limit.of(1))).thenReturn(List.of());

		final Optional<ClaimedTask> result = taskExecutionService.claimNextPlannedTask(jobExecutionId);

		assertTrue(result.isEmpty());
		verify(taskExecutionRepository, never()).updateStatusById(any(), any());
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
}

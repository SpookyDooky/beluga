package com.beluga.service.job;

import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.persistence.repository.JobExecutionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobExecutionServiceTest {

	@Mock
	private JobExecutionRepository jobExecutionRepository;

	@InjectMocks
	private JobExecutionService jobExecutionService;

	@Test
	void shouldFindAllByStatus() {
		final Set<JobStatus> statuses = Set.of(JobStatus.ACTIVE, JobStatus.PAUSED);
		final JobExecution jobExecution = mock();
		final List<JobExecution> jobExecutions = List.of(jobExecution);
		when(jobExecutionRepository.findByStatusIn(statuses)).thenReturn(jobExecutions);

		assertSame(jobExecutions, jobExecutionService.findAllByStatus(statuses));
	}

	@Test
	void shouldFindByIdAndJobDefinitionId() {
		final Long jobExecutionId = 1L;
		final Long jobDefinitionId = 2L;

		final Optional<JobExecution> jobExecutionOptional = Optional.of(mock());
		when(jobExecutionRepository.findByIdAndJobDefinitionId(
				jobExecutionId,
				jobDefinitionId
		)).thenReturn(jobExecutionOptional);

		assertSame(jobExecutionOptional, jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId));
	}

	@Test
	void shouldGetByIdAndJobDefinitionId() {
		final Long jobExecutionId = 1L;
		final Long jobDefinitionId = 2L;

		final JobExecution jobExecution = mock();
		when(jobExecutionRepository.findByIdAndJobDefinitionId(
				jobExecutionId,
				jobDefinitionId
		)).thenReturn(Optional.of(jobExecution));

		assertSame(jobExecution, jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId));
	}

	@Test
	void shouldNotGetByIdAndJobDefinitionIdWhenExecutionDoesNotBelongToJob() {
		final Long jobExecutionId = 1L;
		final Long jobDefinitionId = 2L;
		when(jobExecutionRepository.findByIdAndJobDefinitionId(
				jobExecutionId,
				jobDefinitionId
		)).thenReturn(Optional.empty());

		assertThrows(
				JobExecutionNotFoundException.class,
				() -> jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)
		);
	}

	@Test
	void shouldSave() {
		final JobExecution jobExecution = mock();
		when(jobExecutionRepository.save(jobExecution)).thenReturn(jobExecution);

		assertSame(jobExecution, jobExecutionService.save(jobExecution));
	}
}

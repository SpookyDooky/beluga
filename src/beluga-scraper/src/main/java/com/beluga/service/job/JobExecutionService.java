package com.beluga.service.job;

import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.persistence.repository.JobExecutionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Service
public class JobExecutionService {

	private final JobExecutionRepository jobExecutionRepository;

	public JobExecutionService(final JobExecutionRepository jobExecutionRepository) {
		this.jobExecutionRepository = jobExecutionRepository;
	}

	@Transactional(propagation = MANDATORY)
	public List<JobExecution> findAllByStatus(final Collection<JobStatus> statuses) {
		return jobExecutionRepository.findByStatusIn(statuses);
	}

	/**
	 * Finds a {@link JobExecution} of a {@link JobDefinition}.
	 *
	 * @param id              the id of the {@link JobExecution}.
	 * @param jobDefinitionId the id of the {@link JobDefinition} it must belong to.
	 * @return the {@link JobExecution}, empty if it doesn't exist or belongs to another {@link JobDefinition}.
	 */
	@Transactional(propagation = MANDATORY)
	public Optional<JobExecution> findByIdAndJobDefinitionId(final Long id,
	                                                         final Long jobDefinitionId) {
		return jobExecutionRepository.findByIdAndJobDefinitionId(id, jobDefinitionId);
	}

	/**
	 * Retrieves a {@link JobExecution} of a {@link JobDefinition}.
	 *
	 * @param id              the id of the {@link JobExecution}.
	 * @param jobDefinitionId the id of the {@link JobDefinition} it must belong to.
	 * @return the {@link JobExecution}.
	 * @throws JobExecutionNotFoundException in case it doesn't exist or belongs to another {@link JobDefinition}.
	 */
	@Transactional(propagation = MANDATORY)
	public JobExecution getByIdAndJobDefinitionId(final Long id,
	                                              final Long jobDefinitionId) {
		return jobExecutionRepository.findByIdAndJobDefinitionId(id, jobDefinitionId)
				.orElseThrow(() -> new JobExecutionNotFoundException(id));
	}

	@Transactional(propagation = MANDATORY)
	public JobExecution save(final JobExecution jobExecution) {
		return jobExecutionRepository.save(jobExecution);
	}
}

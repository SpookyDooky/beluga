package com.beluga.service.job;

import com.beluga.execution.model.job.Job;
import com.beluga.mapper.job.JobMapper;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Service
public class JobService {

	private final JobDefinitionService jobDefinitionService;
	private final JobMapper jobMapper;
	private final TaskExecutionService taskExecutionService;
	
	public JobService(final JobDefinitionService jobDefinitionService,
	                  final JobMapper jobMapper,
	                  final TaskExecutionService taskExecutionService) {
		this.jobDefinitionService = jobDefinitionService;
		this.jobMapper = jobMapper;
		this.taskExecutionService = taskExecutionService;
	}
	
	/**
	 * Creates a new {@link JobExecution} with a PLANNED task for every active task definition, and the {@link Job} that
	 * runs it. The tasks are created with a single insert and are not loaded: the {@link Job} claims them one at a time.
	 *
	 * @param jobDefinitionId {@link JobDefinition} id.
	 * @return a new {@link Job}
	 */
	@Transactional
	public Job createJobByJobDefinitionId(final Long jobDefinitionId) {
		final JobDefinition jobDefinition = jobDefinitionService.getById(jobDefinitionId);
		
		jobDefinition.addExecution(new JobExecution());
		jobDefinitionService.save(jobDefinition);
		
		final JobExecution jobExecution = jobDefinition.getMostRecentExecution().get();
		taskExecutionService.createPlannedTasks(jobExecution.getId(), jobDefinitionId);
		
		return createJob(jobExecution);
	}
	
	/**
	 * Creates the {@link Job} that runs an existing {@link JobExecution}, for example when it is resumed or recovered. It
	 * holds a snapshot of the current configuration of the {@link JobDefinition}, which is used for the whole run.
	 *
	 * @param jobExecution the {@link JobExecution} to run.
	 * @return the {@link Job}.
	 */
	@Transactional(propagation = MANDATORY)
	public Job createJob(final JobExecution jobExecution) {
		final Job job = jobMapper.map(jobExecution.getJobDefinition());
		job.setId(jobExecution.getId());
		
		return job;
	}
}

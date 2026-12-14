package com.beluga.execution.event.job;

import com.beluga.model.job_definition.JobExecution;

/**
 * A run of a {@link JobExecution} has ended: it found no PLANNED task left to claim and
 * none of the execution's tasks is ACTIVE anymore. This does not mean the execution is finished: the run also ends after
 * a pause or a stop. The handler decides from the database whether the execution is COMPLETED, PAUSED or left alone.
 */
public class JobRunEndedEvent extends JobEvent {
	
	private final Long jobExecutionId;
	
	public JobRunEndedEvent(final Long jobDefinitionId,
	                        final Long jobExecutionId) {
		super(jobDefinitionId);
		this.jobExecutionId = jobExecutionId;
	}
	
	public Long getJobExecutionId() {
		return jobExecutionId;
	}
}

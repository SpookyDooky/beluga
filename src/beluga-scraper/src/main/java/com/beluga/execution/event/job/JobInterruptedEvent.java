package com.beluga.execution.event.job;

/**
 * Published when an interrupted (paused or stopped) run of a job has no tasks running anymore.
 */
public class JobInterruptedEvent extends JobEvent {
	
	private final Long jobExecutionId;
	
	public JobInterruptedEvent(final Long jobDefinitionId,
	                           final Long jobExecutionId) {
		super(jobDefinitionId);
		this.jobExecutionId = jobExecutionId;
	}
	
	public Long getJobExecutionId() {
		return jobExecutionId;
	}
}
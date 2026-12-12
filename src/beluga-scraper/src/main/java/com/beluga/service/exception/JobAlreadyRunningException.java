package com.beluga.service.exception;

import com.beluga.model.job_definition.JobStatus;

/**
 * Thrown when a job is started while one of its executions is still running.
 */
public class JobAlreadyRunningException extends RuntimeException {

	public JobAlreadyRunningException(final Long jobDefinitionId,
	                                  final Long jobExecutionId,
	                                  final JobStatus status) {
		super("Job " + jobDefinitionId + " already has execution " + jobExecutionId + " in status " + status + ".");
	}
}

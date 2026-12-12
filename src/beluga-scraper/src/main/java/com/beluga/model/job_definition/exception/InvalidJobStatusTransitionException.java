package com.beluga.model.job_definition.exception;

import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;

/**
 * Thrown when a {@link JobExecution} is asked to move to a status that isn't allowed from its current status.
 */
public class InvalidJobStatusTransitionException extends RuntimeException {

	public InvalidJobStatusTransitionException(final Long jobExecutionId,
	                                           final JobStatus currentStatus,
	                                           final JobStatus requestedStatus) {
		super("Execution " + jobExecutionId + " is " + currentStatus + " and can't be changed to " + requestedStatus + ".");
	}
}

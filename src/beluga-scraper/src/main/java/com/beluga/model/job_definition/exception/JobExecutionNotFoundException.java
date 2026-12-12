package com.beluga.model.job_definition.exception;

import jakarta.persistence.EntityNotFoundException;

public class JobExecutionNotFoundException extends EntityNotFoundException {

	public JobExecutionNotFoundException(final Long jobExecutionId) {
		super("Could not find execution with specified id " + jobExecutionId + ".");
	}
}

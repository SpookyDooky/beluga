package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobEvent;
import com.beluga.execution.event.job.JobFinishedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.logging.ContextLogger;
import com.beluga.service.job.JobDefinitionService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Handles {@link JobEvent}'s.
 */
@Component
public class JobEventHandler {
	
	private final ContextLogger logger;
	private final JobDefinitionService jobDefinitionService;
	
	public JobEventHandler(final ContextLogger logger,
	                       final JobDefinitionService jobDefinitionService) {
		this.logger = logger;
		this.jobDefinitionService = jobDefinitionService;
	}
	
	@EventListener
	public void onJobStartedEvent(final JobStartedEvent jobStartedEvent) {
		jobDefinitionService.activateJobExecution(
				jobStartedEvent.getJobDefinitionId(),
				jobStartedEvent.getJobExecutionId()
		);
	}

	@EventListener
	public void onJobFinishedEvent(final JobFinishedEvent event) {
		jobDefinitionService.completeJobExecution(
				event.getJobDefinitionId(),
				event.getJobExecutionId()
		);
	}
}

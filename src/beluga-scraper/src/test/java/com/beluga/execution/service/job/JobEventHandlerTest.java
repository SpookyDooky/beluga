package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobRunEndedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.service.job.JobDefinitionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobEventHandlerTest {

	@Mock
	private JobDefinitionService jobDefinitionService;
	
	@InjectMocks
	private JobEventHandler jobEventHandler;
	
	@Test
	void shouldOnJobStartedEvent() {
		final JobStartedEvent event = Instancio.create(JobStartedEvent.class);
		
		jobEventHandler.onJobStartedEvent(event);
		
		verify(jobDefinitionService).activateJobExecution(event.getJobDefinitionId(), event.getJobExecutionId());
	}
	
	@Test
	void shouldOnJobRunEndedEvent() {
		final JobRunEndedEvent event = Instancio.create(JobRunEndedEvent.class);
		
		jobEventHandler.onJobRunEndedEvent(event);
		
		verify(jobDefinitionService).finishJobExecutionRun(event.getJobDefinitionId(), event.getJobExecutionId());
	}
}

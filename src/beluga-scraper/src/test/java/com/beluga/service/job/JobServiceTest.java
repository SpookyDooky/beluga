package com.beluga.service.job;

import com.beluga.execution.model.job.Job;
import com.beluga.mapper.job.JobMapper;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.service.task.TaskExecutionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

	@Mock
	private JobDefinitionService jobDefinitionService;
	@Mock
	private JobMapper jobMapper;
	@Mock
	private TaskExecutionService taskExecutionService;
	
	@InjectMocks
	private JobService jobService;
	
	@Test
	void shouldCreateJobByDefinitionId() {
		final JobDefinition jobDefinition = spy(
				Instancio.of(JobDefinition.class)
						.ignore(field(JobDefinition::getExecutions))
						.create()
		);
		when(jobDefinitionService.getById(jobDefinition.getId())).thenReturn(jobDefinition);
		// Saving assigns the new execution its id.
		final Long jobExecutionId = 456L;
		doAnswer(invocation -> {
			jobDefinition.getMostRecentExecution().get().setId(jobExecutionId);
			return jobDefinition;
		}).when(jobDefinitionService).save(jobDefinition);
		
		final Job job = Instancio.create(Job.class);
		when(jobMapper.map(jobDefinition)).thenReturn(job);
		
		final Job result = jobService.createJobByJobDefinitionId(jobDefinition.getId());
		
		assertSame(job, result);
		assertEquals(jobExecutionId, result.getId());
		verify(jobDefinition).addExecution(any());
	}
	
	@Test
	void shouldCreatePlannedTasksWhenCreatingJobByDefinitionId() {
		final JobDefinition jobDefinition = spy(
				Instancio.of(JobDefinition.class)
						.ignore(field(JobDefinition::getExecutions))
						.create()
		);
		when(jobDefinitionService.getById(jobDefinition.getId())).thenReturn(jobDefinition);
		final Long jobExecutionId = 456L;
		doAnswer(invocation -> {
			jobDefinition.getMostRecentExecution().get().setId(jobExecutionId);
			return jobDefinition;
		}).when(jobDefinitionService).save(jobDefinition);
		when(jobMapper.map(jobDefinition)).thenReturn(Instancio.create(Job.class));
		
		jobService.createJobByJobDefinitionId(jobDefinition.getId());
		
		verify(taskExecutionService).createPlannedTasks(jobExecutionId, jobDefinition.getId());
	}
	
	@Test
	void shouldCreateJob() {
		final JobDefinition jobDefinition = mock();
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getJobDefinition), jobDefinition)
				.create();
		
		final Job expected = new Job();
		when(jobMapper.map(jobDefinition)).thenReturn(expected);
		
		final Job result = jobService.createJob(jobExecution);
		
		assertSame(expected, result);
		assertEquals(jobExecution.getId(), result.getId());
	}
	
	@Test
	void shouldRequireTransactionForCreatingJob() throws NoSuchMethodException {
		final Transactional transactional = JobService.class
				.getMethod("createJob", JobExecution.class)
				.getAnnotation(Transactional.class);

		assertEquals(Propagation.MANDATORY, transactional.propagation());
	}
}

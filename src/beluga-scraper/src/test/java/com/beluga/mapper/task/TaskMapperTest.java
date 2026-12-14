package com.beluga.mapper.task;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.ScrapingConfiguration;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.mapper.task.configuration.ScrapingConfigurationMapper;
import com.beluga.model.job_definition.JobDefinition;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.instancio.settings.Keys.COLLECTION_MAX_SIZE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskMapperTest {

	@Mock
	private ScrapingConfigurationMapper scrapingConfigurationMapper;

	@InjectMocks
	private TaskMapperImpl mapper;
	
	@Test
	void shouldMap() {
		final TaskDefinition taskDefinition = Instancio.create(TaskDefinition.class);
		final JobDefinition jobDefinition = Instancio.of(JobDefinition.class)
				.withSetting(COLLECTION_MAX_SIZE, 1)
				.create();

		final ScrapingConfiguration scrapingConfiguration = mock();
		when(scrapingConfigurationMapper.map(jobDefinition.getScrapingDefinition())).thenReturn(scrapingConfiguration);

		final Task task = mapper.map(jobDefinition, taskDefinition);
		
		assertEquals(taskDefinition.getUrl(), task.getUrl());
		assertSame(scrapingConfiguration, task.getScrapingConfiguration());
	}
	
	@Test
	void shouldMapClaimedTaskOfJob() {
		final Job job = Instancio.of(Job.class)
				.withSetting(COLLECTION_MAX_SIZE, 1)
				.create();
		final ClaimedTask claimedTask = Instancio.create(ClaimedTask.class);

		final Task task = mapper.map(job, claimedTask);

		assertEquals(claimedTask.id(), task.getId());
		assertEquals(claimedTask.url(), task.getUrl());
		assertSame(job.getScrapingConfiguration(), task.getScrapingConfiguration());
		assertSame(job, task.getJob());
	}

}

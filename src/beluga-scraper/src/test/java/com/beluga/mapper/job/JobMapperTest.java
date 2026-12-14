package com.beluga.mapper.job;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.ScrapingConfiguration;
import com.beluga.mapper.task.configuration.ScrapingConfigurationMapper;
import com.beluga.model.job_definition.JobDefinition;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobMapperTest {

	@Mock
	private ScrapingConfigurationMapper scrapingConfigurationMapper;

	@InjectMocks
	private JobMapperImpl mapper;
	
	@Test
	void shouldMap() {
		final JobDefinition jobDefinition = Instancio.create(JobDefinition.class);

		final ScrapingConfiguration scrapingConfiguration = mock();
		when(scrapingConfigurationMapper.map(jobDefinition.getScrapingDefinition())).thenReturn(scrapingConfiguration);
		
		final Job job = mapper.map(jobDefinition);
		
		assertEquals(jobDefinition.getId(), job.getJobDefinitionId());
		assertEquals(jobDefinition.getName(), job.getJobName());
		assertEquals(jobDefinition.getExecutionDefinition().getTasksPerSecond(), job.getExecutionConfiguration().getTasksPerSecond());
		assertSame(scrapingConfiguration, job.getScrapingConfiguration());
	}
}

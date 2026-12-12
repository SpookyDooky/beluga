package com.beluga.mapper.job;

import com.beluga.execution.model.job.Job;
import com.beluga.mapper.task.configuration.ScrapingConfigurationMapper;
import com.beluga.model.job_definition.JobDefinition;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import static org.mapstruct.InjectionStrategy.CONSTRUCTOR;
import static org.mapstruct.MappingConstants.ComponentModel.SPRING;

@Mapper(
		componentModel = SPRING,
		injectionStrategy = CONSTRUCTOR,
		uses = {
				ScrapingConfigurationMapper.class
		}
)
public interface JobMapper {
	
	@Mapping(target = "jobDefinitionId", source = "id")
	@Mapping(target = "jobName", source = "name")
	@Mapping(target = "executionConfiguration", source = "executionDefinition")
	@Mapping(target = "scrapingConfiguration", source = "scrapingDefinition")
	Job map(JobDefinition jobDefinition);
}

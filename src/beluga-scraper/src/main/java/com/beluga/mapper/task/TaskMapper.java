package com.beluga.mapper.task;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.Task;
import com.beluga.mapper.task.configuration.ScrapingConfigurationMapper;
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
public interface TaskMapper {

	/**
	 * Builds the {@link Task} for a {@link ClaimedTask}, using the scraping configuration of the run's {@link Job}.
	 */
	@Mapping(target = "id", source = "claimedTask.id")
	@Mapping(target = "url", source = "claimedTask.url")
	@Mapping(target = "scrapingConfiguration", source = "job.scrapingConfiguration")
	@Mapping(target = "job", source = "job")
	Task map(Job job, ClaimedTask claimedTask);
}

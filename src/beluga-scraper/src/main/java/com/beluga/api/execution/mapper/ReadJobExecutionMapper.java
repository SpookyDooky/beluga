package com.beluga.api.execution.mapper;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.model.job_definition.JobExecution;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import static org.mapstruct.InjectionStrategy.CONSTRUCTOR;
import static org.mapstruct.MappingConstants.ComponentModel.SPRING;

@Mapper(
		componentModel = SPRING,
		injectionStrategy = CONSTRUCTOR,
		uses = {
				ReadTaskCountsDtoMapper.class
		}
)
public interface ReadJobExecutionMapper {

	@Mapping(target = "taskCounts", source = "id")
	ReadJobExecutionDto map(JobExecution jobExecution);
}

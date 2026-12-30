package com.beluga.mapper.task.configuration.extraction_configuration.json;

import com.beluga.execution.model.task.extraction_configuration.json.JsonExtractionConfiguration;
import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json.JsonExtractionDefinition;
import org.mapstruct.Mapper;

import static org.mapstruct.MappingConstants.ComponentModel.SPRING;

@Mapper(componentModel = SPRING)
public interface JsonExtractionConfigurationMapper {

    JsonExtractionConfiguration map(JsonExtractionDefinition definition);
}

package com.beluga.mapper.job.scraping_configuration.extraction_definition.json;

import com.beluga.api.job.dto.read.extraction_configuration.json.ReadJsonExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.json.WriteJsonExtractionConfigurationDto;
import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json.JsonExtractionDefinition;
import com.beluga.properties.scraping.extraction_configuration.JsonExtractionConfigurationProperties;
import org.mapstruct.Mapper;

import static org.mapstruct.MappingConstants.ComponentModel.SPRING;

@Mapper(componentModel = SPRING)
public interface JsonExtractionDefinitionMapper {

    JsonExtractionDefinition map(WriteJsonExtractionConfigurationDto dto);

    JsonExtractionDefinition map(JsonExtractionConfigurationProperties properties);

    ReadJsonExtractionConfigurationDto map(JsonExtractionDefinition extractionDefinition);
}

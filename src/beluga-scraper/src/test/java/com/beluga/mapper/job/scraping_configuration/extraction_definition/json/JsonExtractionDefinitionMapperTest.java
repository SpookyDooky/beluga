package com.beluga.mapper.job.scraping_configuration.extraction_definition.json;

import com.beluga.api.job.dto.read.extraction_configuration.json.ReadJsonExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.json.WriteJsonExtractionConfigurationDto;
import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json.JsonExtractionDefinition;
import com.beluga.properties.scraping.extraction_configuration.JsonExtractionConfigurationProperties;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JsonExtractionDefinitionMapperTest {

    private final JsonExtractionDefinitionMapper mapper = new JsonExtractionDefinitionMapperImpl();

    @Test
    void shouldMapFromWriteDto() {
        final WriteJsonExtractionConfigurationDto dto = Instancio.create(WriteJsonExtractionConfigurationDto.class);

        final JsonExtractionDefinition definition = mapper.map(dto);

        assertEquals(dto.getPath(), definition.getPath());
        assertEquals(dto.getField(), definition.getField());
    }

    @Test
    void shouldMapFromProperties() {
        final JsonExtractionConfigurationProperties properties = Instancio.create(JsonExtractionConfigurationProperties.class);

        final JsonExtractionDefinition definition = mapper.map(properties);

        assertEquals(properties.getPath(), definition.getPath());
        assertEquals(properties.getField(), definition.getField());
    }

    @Test
    void shouldMapFromExtractionDefinition() {
        final JsonExtractionDefinition definition = Instancio.create(JsonExtractionDefinition.class);

        final ReadJsonExtractionConfigurationDto dto = mapper.map(definition);

        assertEquals(definition.getId(), dto.getId());
        assertEquals(definition.getField(), dto.getField());
        assertEquals(definition.getPath(), dto.getPath());
    }
}
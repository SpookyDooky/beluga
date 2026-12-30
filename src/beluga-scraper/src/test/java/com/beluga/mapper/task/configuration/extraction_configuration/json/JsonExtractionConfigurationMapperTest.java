package com.beluga.mapper.task.configuration.extraction_configuration.json;

import com.beluga.execution.model.task.extraction_configuration.json.JsonExtractionConfiguration;
import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json.JsonExtractionDefinition;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JsonExtractionConfigurationMapperTest {

    private final JsonExtractionConfigurationMapper mapper = new JsonExtractionConfigurationMapperImpl();

    @Test
    void shouldMap() {
        final JsonExtractionDefinition definition = Instancio.create(JsonExtractionDefinition.class);

        final JsonExtractionConfiguration configuration = mapper.map(definition);

        assertEquals(definition.getPath(), configuration.getPath());
        assertEquals(definition.getField(), configuration.getField());
    }
}
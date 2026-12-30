package com.beluga.execution.model.task.extraction_configuration.json;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonExtractionConfigurationTest {

    @Test
    void shouldHaveCorrectType() {
        final JsonExtractionConfiguration configuration = new JsonExtractionConfiguration();

        assertEquals(JSON, configuration.getType());
    }
}
package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final JsonExtractionConfigurationProperties properties = new JsonExtractionConfigurationProperties();

        assertEquals(JSON, properties.getType());
    }
}
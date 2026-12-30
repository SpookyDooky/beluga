package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.TEXT;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TextExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final TextExtractionConfigurationProperties properties = new TextExtractionConfigurationProperties();

        assertEquals(TEXT, properties.getType());
    }
}
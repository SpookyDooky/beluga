package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.IMAGE;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ImageExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final ImageExtractionConfigurationProperties properties = new ImageExtractionConfigurationProperties();

        assertEquals(IMAGE, properties.getType());
    }
}
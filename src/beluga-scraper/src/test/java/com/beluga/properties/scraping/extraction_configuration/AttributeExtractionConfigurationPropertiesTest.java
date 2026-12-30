package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.ATTRIBUTE;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AttributeExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final AttributeExtractionConfigurationProperties properties = new AttributeExtractionConfigurationProperties();

        assertEquals(ATTRIBUTE, properties.getType());
    }
}
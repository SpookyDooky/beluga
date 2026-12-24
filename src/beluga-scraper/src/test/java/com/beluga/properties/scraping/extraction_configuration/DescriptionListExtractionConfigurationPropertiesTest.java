package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.DESCRIPTION_LIST;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DescriptionListExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final DescriptionListExtractionConfigurationProperties properties = new DescriptionListExtractionConfigurationProperties();

        assertEquals(DESCRIPTION_LIST, properties.getType());
    }
}
package com.beluga.properties.scraping.extraction_configuration;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.HTML;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HtmlExtractionConfigurationPropertiesTest {

    @Test
    void shouldGetType() {
        final HtmlExtractionConfigurationProperties properties = new HtmlExtractionConfigurationProperties();

        assertEquals(HTML, properties.getType());
    }
}
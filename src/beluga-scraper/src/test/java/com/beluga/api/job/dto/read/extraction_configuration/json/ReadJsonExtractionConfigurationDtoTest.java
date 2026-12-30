package com.beluga.api.job.dto.read.extraction_configuration.json;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReadJsonExtractionConfigurationDtoTest {

    @Test
    void shouldHaveCorrectType() {
        final ReadJsonExtractionConfigurationDto dto = new ReadJsonExtractionConfigurationDto();

        assertEquals(JSON, dto.getType());
    }
}
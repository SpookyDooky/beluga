package com.beluga.api.job.dto.write.extraction_configuration.json;

import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WriteJsonExtractionConfigurationDtoTest {

    @Test
    void shouldHaveCorrectType() {
        final WriteJsonExtractionConfigurationDto dto = new WriteJsonExtractionConfigurationDto();
        assertEquals(JSON, dto.getType());
    }
}
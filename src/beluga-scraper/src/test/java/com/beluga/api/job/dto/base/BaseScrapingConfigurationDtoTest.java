package com.beluga.api.job.dto.base;

import com.beluga.api.job.dto.write.WriteScrapingConfigurationDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BaseScrapingConfigurationDtoTest {

    @Test
    void shouldBeIsStoreSourceTrueByDefault() {
        final WriteScrapingConfigurationDto dto = new WriteScrapingConfigurationDto();

        assertTrue(dto.isStoreSource());
    }
}
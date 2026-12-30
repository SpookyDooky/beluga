package com.beluga.api.job.dto.write;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WriteScrapingConfigurationDtoTest {

    @Test
    void shouldHasDataPoints() {
        final WriteScrapingConfigurationDto writeScrapingConfigurationDto = Instancio.create(WriteScrapingConfigurationDto.class);

        assertTrue(writeScrapingConfigurationDto.hasDataPoints());
    }

    @ParameterizedTest
    @MethodSource
    void shouldNotHasDataPoints(final WriteScrapingConfigurationDto writeScrapingConfigurationDto) {
        assertFalse(writeScrapingConfigurationDto.hasDataPoints());
    }

    static Stream<Arguments> shouldNotHasDataPoints() {
        return Stream.of(
                Instancio.of(WriteScrapingConfigurationDto.class)
                        .ignore(field(WriteScrapingConfigurationDto::getDataPoints))
                        .create(),
                Instancio.of(WriteScrapingConfigurationDto.class)
                        .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of())
                        .create()
        ).map(Arguments::of);
    }
}
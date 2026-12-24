package com.beluga.model.job_definition.configuration.scraping_configuration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;
import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.INCLUDE;

class ScrapingFormatTest {

    @ParameterizedTest
    @EnumSource(
            value = ExtractionType.class,
            mode = INCLUDE,
            names = {
                    "HTML",
                    "IMAGE",
                    "DESCRIPTION_LIST",
                    "TEXT",
                    "ATTRIBUTE"
            }
    )
    public void htmlFormatShouldSupportCorrectTypes(final ExtractionType extractionType) {
        assertTrue(HTML.supports(extractionType));
    }

    @ParameterizedTest
    @EnumSource(
            value = ExtractionType.class,
            mode = INCLUDE,
            names = {
                    "JSON"
            }
    )
    public void jsonFormatShouldSupportCorrectTypes(final ExtractionType extractionType) {
        assertTrue(JSON.supports(extractionType));
    }
}
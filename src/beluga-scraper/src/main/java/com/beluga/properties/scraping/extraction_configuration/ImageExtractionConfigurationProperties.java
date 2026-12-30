package com.beluga.properties.scraping.extraction_configuration;

import com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.IMAGE;

/**
 * Extracts an image. Not supported until v1.1.
 */
public final class ImageExtractionConfigurationProperties implements ExtractionTypeProperties {

    @Override
    public ExtractionType getType() {
        return IMAGE;
    }
}

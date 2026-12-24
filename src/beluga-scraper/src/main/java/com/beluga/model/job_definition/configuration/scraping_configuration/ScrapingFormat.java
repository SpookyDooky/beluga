package com.beluga.model.job_definition.configuration.scraping_configuration;

import java.util.Set;


/**
 * The format of the pages a job scrapes. It decides how the item selector and the data points are interpreted.
 */
public enum ScrapingFormat {
    HTML(Set.of(
            ExtractionType.TEXT,
            ExtractionType.ATTRIBUTE,
            ExtractionType.IMAGE,
            ExtractionType.HTML,
            ExtractionType.DESCRIPTION_LIST
    )),

    JSON(Set.of(
            ExtractionType.JSON
    ));

    private final Set<ExtractionType> supportedExtractionTypes;

    ScrapingFormat(final Set<ExtractionType> supportedExtractionTypes) {
        this.supportedExtractionTypes = supportedExtractionTypes;
    }

    public boolean supports(final ExtractionType extractionType) {
        return supportedExtractionTypes.contains(extractionType);
    }
}

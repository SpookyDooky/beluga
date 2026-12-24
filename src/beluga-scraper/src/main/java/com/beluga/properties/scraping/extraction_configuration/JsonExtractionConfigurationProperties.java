package com.beluga.properties.scraping.extraction_configuration;

import com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType;
import com.beluga.scraping.validation.annotation.ValidJsonPath;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;

/**
 * Extracts a value from a JSON item. Only allowed in jobs with the JSON format.
 */
public final class JsonExtractionConfigurationProperties implements ExtractionTypeProperties {

    /**
     * JSONPath of the value to extract, where $ is the item.
     */
    @NotNull
    @ValidJsonPath
    private String path;

    /**
     * Name of the property in the results.
     */
    @NotBlank
    private String field;

    public String getPath() {
        return path;
    }

    public void setPath(final String path) {
        this.path = path;
    }

    public String getField() {
        return field;
    }

    public void setField(final String field) {
        this.field = field;
    }

    @Override
    public ExtractionType getType() {
        return JSON;
    }
}

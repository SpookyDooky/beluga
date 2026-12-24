package com.beluga.api.job.dto.read.extraction_configuration.json;

import com.beluga.api.job.dto.read.extraction_configuration.ReadExtractionConfigurationDto;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;

public class ReadJsonExtractionConfigurationDto extends ReadExtractionConfigurationDto {

    private String path;
    private String field;

    public ReadJsonExtractionConfigurationDto() {
        super(JSON);
    }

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
}

package com.beluga.execution.model.task.extraction_configuration.json;

import com.beluga.execution.model.task.extraction_configuration.ExtractionConfiguration;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;

public class JsonExtractionConfiguration extends ExtractionConfiguration {

    private String path;
    private String field;

    public JsonExtractionConfiguration() {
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

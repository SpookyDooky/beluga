package com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json;

import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.ExtractionDefinition;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;

@Entity
@DiscriminatorValue("JSON")
public class JsonExtractionDefinition extends ExtractionDefinition {

    private String path;
    private String field;

    public JsonExtractionDefinition() {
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

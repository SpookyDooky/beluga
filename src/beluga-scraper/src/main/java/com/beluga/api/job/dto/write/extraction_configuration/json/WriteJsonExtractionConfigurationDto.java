package com.beluga.api.job.dto.write.extraction_configuration.json;

import com.beluga.api.job.dto.write.extraction_configuration.WriteExtractionConfigurationDto;
import com.beluga.scraping.validation.annotation.ValidJsonPath;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;

public class WriteJsonExtractionConfigurationDto extends WriteExtractionConfigurationDto {

    @NotNull
    @ValidJsonPath
    private String path;
    @NotBlank
    private String field;

    public WriteJsonExtractionConfigurationDto() {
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

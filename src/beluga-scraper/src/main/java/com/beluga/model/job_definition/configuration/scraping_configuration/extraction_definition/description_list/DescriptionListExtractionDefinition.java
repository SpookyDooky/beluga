package com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.description_list;

import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.ExtractionDefinition;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

import java.util.List;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.DESCRIPTION_LIST;
import static jakarta.persistence.CascadeType.ALL;

@Entity
@DiscriminatorValue("DESCRIPTION_LIST")
public class DescriptionListExtractionDefinition extends ExtractionDefinition {

    private String selector;

    @OneToMany(
            cascade = ALL,
            mappedBy = "descriptionListExtractionDefinition"
    )
    @OrderBy("id")
    private List<DescriptionListExtractionDataPointDefinition> dataPoints;

    public DescriptionListExtractionDefinition() {
        super(DESCRIPTION_LIST);
    }

    public String getSelector() {
        return selector;
    }

    public void setSelector(final String selector) {
        this.selector = selector;
    }

    public List<DescriptionListExtractionDataPointDefinition> getDataPoints() {
        return dataPoints;
    }

    public void setDataPoints(final List<DescriptionListExtractionDataPointDefinition> dataPoints) {
        this.dataPoints = dataPoints;
        dataPoints.forEach(dataPoint -> dataPoint.setDescriptionListExtractionDefinition(this));
    }
}

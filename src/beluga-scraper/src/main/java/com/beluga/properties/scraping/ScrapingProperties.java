package com.beluga.properties.scraping;

import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;
import com.beluga.properties.scraping.extraction_configuration.ExtractionConfigurationProperties;
import com.beluga.properties.scraping.validation.annotation.HasValidScrapingFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;

@HasValidScrapingFormat
public class ScrapingProperties {
	
	@NotNull
	private ScrapingFormat format = HTML;
	/**
	 * A CSS selector for HTML, a JSONPath for JSON.
	 */
	@NotBlank
	private String itemSelector;
	private boolean storeSource = true;
	private List<@Valid ExtractionConfigurationProperties> dataPoints = new ArrayList<>();

	public ScrapingFormat getFormat() {
		return format;
	}
	
	public void setFormat(final ScrapingFormat format) {
		this.format = format;
	}
	
	public String getItemSelector() {
		return itemSelector;
	}
	
	public void setItemSelector(final String itemSelector) {
		this.itemSelector = itemSelector;
	}

	public boolean isStoreSource() {
		return storeSource;
	}
	
	public void setStoreSource(final boolean storeSource) {
		this.storeSource = storeSource;
	}

	public List<ExtractionConfigurationProperties> getDataPoints() {
		return dataPoints;
	}

	public void setDataPoints(final List<ExtractionConfigurationProperties> dataPoints) {
		this.dataPoints = dataPoints;
	}
}

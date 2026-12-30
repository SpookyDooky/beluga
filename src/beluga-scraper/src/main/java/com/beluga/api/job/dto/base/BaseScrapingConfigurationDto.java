package com.beluga.api.job.dto.base;

import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;

public abstract class BaseScrapingConfigurationDto {
	
	@NotNull
	private ScrapingFormat format = HTML;
	
	/**
	 * A CSS selector for HTML, a JSONPath for JSON.
	 */
	@NotEmpty
	private String itemSelector;
	
	private boolean storeSource = true;
	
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
}

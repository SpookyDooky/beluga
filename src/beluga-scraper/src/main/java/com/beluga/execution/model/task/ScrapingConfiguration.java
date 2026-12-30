package com.beluga.execution.model.task;

import com.beluga.execution.model.task.extraction_configuration.ExtractionConfiguration;
import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;

import java.util.ArrayList;
import java.util.List;

public class ScrapingConfiguration {

	private Long id;
	private ScrapingFormat format;
	private String itemSelector;
	private boolean storeSource;
	private final List<ExtractionConfiguration> extractionConfigurations = new ArrayList<>();
	
	public Long getId() {
		return id;
	}
	
	public void setId(final Long id) {
		this.id = id;
	}
	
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
	
	public List<ExtractionConfiguration> getExtractionConfigurations() {
		return extractionConfigurations;
	}
	
	public void setExtractionConfigurations(final List<ExtractionConfiguration> extractionConfigurations) {
		this.extractionConfigurations.clear();
		this.extractionConfigurations.addAll(extractionConfigurations);
	}
}

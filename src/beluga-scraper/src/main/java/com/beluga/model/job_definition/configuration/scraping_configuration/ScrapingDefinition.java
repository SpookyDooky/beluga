package com.beluga.model.job_definition.configuration.scraping_configuration;

import com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.ExtractionDefinition;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

import java.util.ArrayList;
import java.util.List;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;
import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.GenerationType.IDENTITY;

@Entity
public class ScrapingDefinition {
	
	@Id
	@GeneratedValue(strategy = IDENTITY)
	private Long id;
	
	@Enumerated(STRING)
	private ScrapingFormat format = HTML;
	private String itemSelector;
	private boolean storeSource = true;
	
	@OneToMany(
			cascade = ALL,
			mappedBy = "scrapingDefinition",
			orphanRemoval = true
	)
	@OrderBy("id")
	private final List<ExtractionDefinition> extractionDefinitions = new ArrayList<>();
	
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
	
	public List<ExtractionDefinition> getExtractionDefinitions() {
		return extractionDefinitions;
	}
	
	public void setExtractionDefinitions(final List<ExtractionDefinition> extractionDefinitions) {
		this.extractionDefinitions.clear();
		this.extractionDefinitions.addAll(extractionDefinitions);
		this.extractionDefinitions.forEach(extractionDefinition -> {
			extractionDefinition.setScrapingDefinition(this);
		});
	}
}

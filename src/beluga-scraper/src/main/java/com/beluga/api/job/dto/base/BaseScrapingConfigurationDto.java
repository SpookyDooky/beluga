package com.beluga.api.job.dto.base;

import jakarta.validation.constraints.NotEmpty;

public abstract class BaseScrapingConfigurationDto {
	
	@NotEmpty
	private String itemSelector;
	
	private boolean storeSource = true;
	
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

package com.beluga.properties.scraping.execution;

import jakarta.validation.constraints.Positive;

public class ExecutionProperties {

	/**
	 * Maximum tasks per second for a job, default 1.
	 */
	@Positive
	private double tasksPerSecond = 1;

	public double getTasksPerSecond() {
		return tasksPerSecond;
	}
	
	public void setTasksPerSecond(final double tasksPerSecond) {
		this.tasksPerSecond = tasksPerSecond;
	}
}

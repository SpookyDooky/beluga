package com.beluga.execution.model.job;

import com.beluga.execution.model.task.ScrapingConfiguration;
import com.beluga.execution.model.task.Task;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;

import java.util.ArrayList;
import java.util.List;

/**
 * This is aimed at the execution of a {@link JobDefinition}.
 */
public class Job {
	
	/**
	 * This is the id of the {@link JobExecution}.
	 */
	private Long id;
	
	private Long jobDefinitionId;
	private String jobName;

	private ExecutionConfiguration executionConfiguration;
	/**
	 * The scraping configuration of the {@link JobDefinition} when the run started, used for every task of the run.
	 */
	private ScrapingConfiguration scrapingConfiguration;
	
	private final List<Task> tasks = new ArrayList<>();
	
	public Long getId() {
		return id;
	}
	
	public void setId(final Long id) {
		this.id = id;
	}
	
	public Long getJobDefinitionId() {
		return jobDefinitionId;
	}
	
	public void setJobDefinitionId(final Long jobDefinitionId) {
		this.jobDefinitionId = jobDefinitionId;
	}
	
	public String getJobName() {
		return jobName;
	}
	
	public void setJobName(final String jobName) {
		this.jobName = jobName;
	}
	
	public ExecutionConfiguration getExecutionConfiguration() {
		return executionConfiguration;
	}
	
	public void setExecutionConfiguration(final ExecutionConfiguration executionConfiguration) {
		this.executionConfiguration = executionConfiguration;
	}

	public ScrapingConfiguration getScrapingConfiguration() {
		return scrapingConfiguration;
	}
	
	public void setScrapingConfiguration(final ScrapingConfiguration scrapingConfiguration) {
		this.scrapingConfiguration = scrapingConfiguration;
	}
	
	public List<Task> getTasks() {
		return tasks;
	}
	
	public void setTasks(final List<Task> tasks) {
		this.tasks.clear();
		this.tasks.addAll(tasks);
	}
}

package com.beluga.model.job_definition;

import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.COMPLETED;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static com.beluga.model.job_definition.JobStatus.PAUSING;
import static com.beluga.model.job_definition.JobStatus.PLANNED;
import static com.beluga.model.job_definition.JobStatus.STOPPED;
import static jakarta.persistence.CascadeType.ALL;
import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.GenerationType.IDENTITY;

@Entity
public class JobExecution {
	
	/**
	 * The statuses an execution may move to from each status. A status that isn't listed allows no transitions.
	 */
	private static final Map<JobStatus, Set<JobStatus>> ALLOWED_TRANSITIONS = Map.of(
			PLANNED, Set.of(ACTIVE, PAUSING, STOPPED),
			ACTIVE, Set.of(PAUSING, STOPPED, COMPLETED),
			PAUSING, Set.of(PAUSED, STOPPED, COMPLETED),
			PAUSED, Set.of(ACTIVE, STOPPED)
	);

	/**
	 * The statuses in which an execution still counts as running, so no other execution of the job may start.
	 */
	private static final Set<JobStatus> RUNNING_STATUSES = Set.of(PLANNED, ACTIVE, PAUSING, PAUSED);
	
	@Id
	@GeneratedValue(strategy = IDENTITY)
	private Long id;
	
	private Instant executedAt = Instant.now();
	
	@Enumerated(STRING)
	private JobStatus status = PLANNED;
	
	@ManyToOne
	@JoinColumn(name = "job_definition_id")
	private JobDefinition jobDefinition;
	
	@OneToMany(
			cascade = ALL,
			mappedBy = "jobExecution"
	)
	private List<TaskExecution> tasks = new ArrayList<>();
	
	public Long getId() {
		return id;
	}
	
	public void setId(final Long id) {
		this.id = id;
	}
	
	public Instant getExecutedAt() {
		return executedAt;
	}
	
	public void setExecutedAt(final Instant executedAt) {
		this.executedAt = executedAt;
	}
	
	public JobStatus getStatus() {
		return status;
	}
	
	public void setStatus(final JobStatus status) {
		this.status = status;
	}
	
	/**
	 * Moves the execution to a new status.
	 *
	 * @param status the status to move to.
	 * @throws InvalidJobStatusTransitionException when the current status doesn't allow moving to the status.
	 */
	public void transitionTo(final JobStatus status) {
		if (!ALLOWED_TRANSITIONS.getOrDefault(this.status, Set.of()).contains(status)) {
			throw new InvalidJobStatusTransitionException(id, this.status, status);
		}
		
		this.status = status;
	}

	public boolean isRunning() {
		return RUNNING_STATUSES.contains(status);
	}

	public boolean isPausing() {
		return PAUSING == status;
	}

	public boolean isPaused() {
		return PAUSED == status;
	}

	public boolean isPlanned() {
		return PLANNED == status;
	}

	public boolean isActive() {
		return ACTIVE == status;
	}

	public JobDefinition getJobDefinition() {
		return jobDefinition;
	}
	
	public void setJobDefinition(final JobDefinition jobDefinition) {
		this.jobDefinition = jobDefinition;
	}
	
	public List<TaskExecution> getTasks() {
		return tasks;
	}
	
	public List<TaskExecution> getTasksByStatus(final TaskStatus status) {
		return tasks.stream()
				.filter(task -> task.getStatus() == status)
				.toList();
	}
	
	public void setTasks(final List<TaskExecution> tasks) {
		tasks.forEach(this::addTask);
	}
	
	public void addTask(final TaskExecution task) {
		task.setJobExecution(this);
		tasks.add(task);
	}
}

package com.beluga.persistence.repository;

import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobExecution;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TaskExecutionRepository extends JpaRepository<TaskExecution, Long> {
	Page<TaskExecution> findByJobExecution(JobExecution jobExecution, Pageable pageable);
	List<TaskExecution> findByJobExecutionAndStatusIn(JobExecution jobExecution, Collection<TaskStatus> statuses);

	/**
	 * Finds the first {@link TaskExecution} of a {@link JobExecution} with a status, by id, and locks its row
	 * ({@code SELECT ... FOR UPDATE} on PostgreSQL; SQLite has no row locks but runs every transaction one at a time).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<TaskExecution> findFirstByJobExecutionIdAndStatusOrderByIdAsc(Long jobExecutionId, TaskStatus status);

	boolean existsByJobExecutionIdAndStatusIn(Long jobExecutionId, Collection<TaskStatus> statuses);

	@Modifying(flushAutomatically = true)
	@Query("""
			update TaskExecution taskExecution set taskExecution.status = :status
			where taskExecution.jobExecution.id = :jobExecutionId and taskExecution.status in :currentStatuses
			""")
	int updateStatusByJobExecutionIdAndStatusIn(@Param("jobExecutionId") Long jobExecutionId,
	                                            @Param("currentStatuses") Collection<TaskStatus> currentStatuses,
	                                            @Param("status") TaskStatus status);

	@Modifying(flushAutomatically = true)
	@Query(
			nativeQuery = true,
			value = """
					insert into task_execution (job_execution_id, task_definition_id, status)
					select :jobExecutionId, id, 'PLANNED' from task_definition
					where active and job_definition_id = :jobDefinitionId
					"""
	)
	int insertPlannedTasksForActiveTaskDefinitions(@Param("jobExecutionId") Long jobExecutionId,
	                                               @Param("jobDefinitionId") Long jobDefinitionId);
}

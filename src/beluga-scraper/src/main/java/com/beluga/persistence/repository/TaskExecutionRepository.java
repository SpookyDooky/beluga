package com.beluga.persistence.repository;

import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobExecution;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface TaskExecutionRepository extends JpaRepository<TaskExecution, Long> {
	/**
	 * Lock timeout that makes Hibernate skip rows locked by another transaction ({@code LockOptions.SKIP_LOCKED}).
	 */
	String SKIP_LOCKED_LOCK_TIMEOUT = "-2";

	Page<TaskExecution> findByJobExecution(JobExecution jobExecution, Pageable pageable);

	/**
	 * Finds the ids of the first {@link TaskExecution}'s of a {@link JobExecution} with a status, by id, up to the limit,
	 * and locks their rows. No joins: PostgreSQL would lock the joined rows too.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = SKIP_LOCKED_LOCK_TIMEOUT))
	@Query("""
			select taskExecution.id from TaskExecution taskExecution
			where taskExecution.jobExecution.id = :jobExecutionId and taskExecution.status = :status
			order by taskExecution.id
			""")
	List<Long> findAndLockIdsToClaim(@Param("jobExecutionId") Long jobExecutionId,
	                                 @Param("status") TaskStatus status,
	                                 Limit limit);

	/**
	 * Finds a {@link TaskExecution} as a {@link ClaimedTask}, so none of the eagerly fetched associations are loaded.
	 */
	@Query("""
			select new com.beluga.execution.model.task.ClaimedTask(taskExecution.id, taskDefinition.url)
			from TaskExecution taskExecution join taskExecution.taskDefinition taskDefinition
			where taskExecution.id = :id
			""")
	ClaimedTask findClaimedTaskById(@Param("id") Long id);

	/**
	 * Finds {@link TaskExecution}'s as {@link ClaimedTask}'s, by id, so none of the eagerly fetched associations are loaded.
	 */
	@Query("""
			select new com.beluga.execution.model.task.ClaimedTask(taskExecution.id, taskDefinition.url)
			from TaskExecution taskExecution join taskExecution.taskDefinition taskDefinition
			where taskExecution.id in :ids
			order by taskExecution.id
			""")
	List<ClaimedTask> findClaimedTasksByIdInOrderById(@Param("ids") Collection<Long> ids);

	@Modifying(flushAutomatically = true)
	@Query("update TaskExecution taskExecution set taskExecution.status = :status where taskExecution.id = :id")
	int updateStatusById(@Param("id") Long id, @Param("status") TaskStatus status);

	@Modifying(flushAutomatically = true)
	@Query("update TaskExecution taskExecution set taskExecution.status = :status where taskExecution.id in :ids")
	int updateStatusByIdIn(@Param("ids") Collection<Long> ids, @Param("status") TaskStatus status);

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

	int countByStatusAndJobExecutionId(TaskStatus status, Long jobExecutionId);
}

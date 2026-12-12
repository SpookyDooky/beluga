package com.beluga.service.task;

import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.result.ResultFile;
import com.beluga.persistence.repository.TaskExecutionRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static com.beluga.execution.model.task.TaskStatus.ACTIVE;
import static com.beluga.execution.model.task.TaskStatus.PLANNED;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Service
public class TaskExecutionService {

    private final TaskExecutionRepository taskExecutionRepository;

    public TaskExecutionService(final TaskExecutionRepository taskExecutionRepository) {
        this.taskExecutionRepository = taskExecutionRepository;
    }

    /**
     * Retrieves a {@link TaskExecution} by its id if it exists.
     *
     * @param id the id of the {@link TaskExecution}.
     * @return the {@link TaskExecution} if it exists otherwise empty.
     */
    @Transactional
    public Optional<TaskExecution> findById(final Long id) {
        return taskExecutionRepository.findById(id);
    }

    /**
     * Retrieves a {@link TaskExecution} by its id.
     *
     * @param id the id of the {@link TaskExecution}.
     * @return the {@link TaskExecution}.
     * @throws EntityNotFoundException if he {@link TaskExecution} does not exists.
     */
    @Transactional(propagation = MANDATORY)
    public TaskExecution getById(final Long id) {
        return taskExecutionRepository.findById(id)
                .orElseThrow(EntityNotFoundException::new);
    }

    /**
     * Saves a {@link TaskExecution}.
     *
     * @param taskExecution the {@link TaskExecution} to save.
     * @return the saved {@link TaskExecution}.
     */
    @Transactional(propagation = MANDATORY)
    public TaskExecution save(final TaskExecution taskExecution) {
        return taskExecutionRepository.save(taskExecution);
    }


    /**
     * Saves multiple {@link TaskExecution}.
     *
     * @param taskExecutions the {@link TaskExecution}'s to save.
     * @return the saved {@link TaskExecution}'s.
     */
    @Transactional(propagation = MANDATORY)
    public List<TaskExecution> saveAll(final List<TaskExecution> taskExecutions) {
        return taskExecutionRepository.saveAll(taskExecutions);
    }

    /**
     * Sets the status of a {@link TaskExecution}.
     *
     * @param id     the id of the {@link TaskExecution}.
     * @param status the status.
     */
    @Transactional
    public void setStatusById(final Long id,
                              final TaskStatus status) {
        final TaskExecution taskExecution = getById(id);
        taskExecution.setStatus(status);

        taskExecutionRepository.save(taskExecution);
    }

    /**
     * Adds a {@link ResultFile} to a {@link TaskExecution}.
     *
     * @param id         of the {@link TaskExecution}.
     * @param resultFile the {@link ResultFile} to add.
     */
    @Transactional
    public void addResultFile(final Long id,
                              final ResultFile resultFile) {
        final TaskExecution taskExecution = getById(id);
        taskExecution.addResultFile(resultFile);

        taskExecutionRepository.save(taskExecution);
    }

    /**
     * Returns all {@link TaskExecution}'s belonging to a {@link JobExecution} as a paginated result.
     *
     * @param jobExecution the {@link JobExecution}.
     * @param pageable     paging data.
     * @return paginated result containing all {@link TaskExecution}'s.
     */
    @Transactional(propagation = MANDATORY)
    public Page<TaskExecution> findByJobExecutionPaged(final JobExecution jobExecution,
                                                       final Pageable pageable) {
        return taskExecutionRepository.findByJobExecution(jobExecution, pageable);
    }

    @Transactional(propagation = MANDATORY)
    public List<TaskExecution> findAllByJobExecutionAndStatus(final JobExecution jobExecution,
                                                              final Collection<TaskStatus> statuses) {
        return taskExecutionRepository.findByJobExecutionAndStatusIn(jobExecution, statuses);
    }

    /**
     * Creates a PLANNED {@link TaskExecution} for every active {@link TaskDefinition} of a {@link JobDefinition}, with a
     * single insert, so the task definitions are never loaded.
     *
     * @param jobExecutionId  the id of the {@link JobExecution} the tasks belong to.
     * @param jobDefinitionId the id of the {@link JobDefinition} whose active task definitions are used.
     * @return the number of {@link TaskExecution}'s created.
     */
    @Transactional(propagation = MANDATORY)
    public int createPlannedTasks(final Long jobExecutionId,
                                  final Long jobDefinitionId) {
        return taskExecutionRepository.insertPlannedTasksForActiveTaskDefinitions(jobExecutionId, jobDefinitionId);
    }

    /**
     * Claims the next PLANNED {@link TaskExecution} of a {@link JobExecution}, in id order, by setting it to ACTIVE.
     * <p>
     * The row is locked while it is claimed, and rows locked by another transaction are skipped. A pause or stop that
     * changes the planned tasks at the same time therefore either reaches the claimed row after the claim, and leaves
     * the now ACTIVE task alone, or locks it first, and the claim skips it.
     *
     * @param jobExecutionId the id of the {@link JobExecution}.
     * @return the claimed task, empty if the {@link JobExecution} has no unlocked PLANNED tasks left.
     */
    @Transactional
    public Optional<ClaimedTask> claimNextPlannedTask(final Long jobExecutionId) {
        return taskExecutionRepository.findIdsToClaim(jobExecutionId, PLANNED, Limit.of(1))
                .stream()
                .findFirst()
                .map(id -> {
                    taskExecutionRepository.updateStatusById(id, ACTIVE);
                    return taskExecutionRepository.findClaimedTaskById(id);
                });
    }

    /**
     * Changes the status of all {@link TaskExecution}'s of a {@link JobExecution} that have one of the current statuses,
     * with a single update, so the tasks are never loaded.
     *
     * @param jobExecutionId  the id of the {@link JobExecution}.
     * @param currentStatuses the statuses of the {@link TaskExecution}'s to change.
     * @param status          the new status.
     */
    @Transactional(propagation = MANDATORY)
    public void setStatusByJobExecutionId(final Long jobExecutionId,
                                          final Collection<TaskStatus> currentStatuses,
                                          final TaskStatus status) {
        taskExecutionRepository.updateStatusByJobExecutionIdAndStatusIn(jobExecutionId, currentStatuses, status);
    }

    /**
     * Checks whether a {@link JobExecution} has any {@link TaskExecution} with one of the statuses.
     *
     * @param jobExecutionId the id of the {@link JobExecution}.
     * @param statuses       the statuses to look for.
     * @return true if at least one {@link TaskExecution} has one of the statuses.
     */
    @Transactional
    public boolean hasTasksWithStatus(final Long jobExecutionId,
                                      final Collection<TaskStatus> statuses) {
        return taskExecutionRepository.existsByJobExecutionIdAndStatusIn(jobExecutionId, statuses);
    }
}

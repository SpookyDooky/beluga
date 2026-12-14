package com.beluga.service.job;

import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.logging.CloseableContext;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.persistence.repository.JobDefinitionRepository;
import com.beluga.service.exception.JobDefinitionNotFoundException;
import com.beluga.service.task.TaskDefinitionService;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URL;
import java.util.*;

import static com.beluga.logging.ContextKeys.JOB_EXECUTION_ID;
import static com.beluga.logging.ContextKeys.JOB_ID;
import static com.beluga.model.job_definition.JobStatus.*;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Service
public class JobDefinitionService {

    private final ContextLogger logger;
    private final JobDefinitionRepository repository;
    private final TaskDefinitionService taskDefinitionService;
    private final TaskExecutionService taskExecutionService;
    private final JobExecutionService jobExecutionService;

    public JobDefinitionService(final ContextLogger logger,
                                final JobDefinitionRepository repository,
                                final TaskDefinitionService taskDefinitionService,
                                final TaskExecutionService taskExecutionService,
                                final JobExecutionService jobExecutionService) {
        this.logger = logger;
        this.repository = repository;
        this.taskDefinitionService = taskDefinitionService;
        this.taskExecutionService = taskExecutionService;
        this.jobExecutionService = jobExecutionService;
    }

    /**
     * Saves a {@link JobDefinition}
     *
     * @param jobDefinition the {@link JobDefinition} to save.
     * @return the saved {@link JobDefinition}.
     */
    @Transactional
    public JobDefinition save(final JobDefinition jobDefinition) {
        return repository.save(jobDefinition);
    }

    /**
     * Retrieves a {@link JobDefinition} by its id.
     *
     * @param id the id of the {@link JobDefinition}.
     * @return the {@link JobDefinition}.
     * @throws JobDefinitionNotFoundException in case no {@link JobDefinition} exists with the id.
     */
    @Transactional(propagation = MANDATORY)
    public JobDefinition getById(final Long id) {
        return repository.findById(id)
                .orElseThrow(JobDefinitionNotFoundException::new);
    }

    /**
     * Retrieves a {@link JobDefinition} by its id and locks its row until the transaction ends. Every status change of
     * the job's {@link JobExecution}s takes this lock first, so those changes are serialized.
     *
     * @param id the id of the {@link JobDefinition}.
     * @return the {@link JobDefinition}.
     * @throws JobDefinitionNotFoundException in case no {@link JobDefinition} exists with the id.
     */
    @Transactional(propagation = MANDATORY)
    public JobDefinition getAndLockByIdForUpdate(final Long id) {
        return repository.findAndLockByIdForUpdate(id)
                .orElseThrow(JobDefinitionNotFoundException::new);
    }

    /**
     * Retrieves a {@link JobDefinition} by its id if it exists.
     *
     * @param id the id of the {@link JobDefinition}.
     * @return the {@link JobDefinition} if it exists or an empty {@link Optional}
     */
    @Transactional(propagation = MANDATORY)
    public Optional<JobDefinition> findById(final Long id) {
        return repository.findById(id);
    }

    @Transactional
    public void setTaskDefinitionsInactiveByUrl(final Long id,
                                                final Collection<URL> urls) {
        final JobDefinition jobDefinition = getById(id);
        jobDefinition.setTaskDefinitionsInactiveByUrl(urls);

        repository.save(jobDefinition);
    }

    /**
     * Moves a {@link JobExecution} from PLANNED to ACTIVE. Any other status is left alone: a resumed or recovered
     * execution is already ACTIVE, and an execution that was paused or stopped before it started must stay that way.
     *
     * @param jobDefinitionId the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  the id of the {@link JobExecution}.
     */
    @Transactional
    public void activateJobExecution(final Long jobDefinitionId,
                                     final Long jobExecutionId) {
        getAndLockByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

        if (jobExecution.isPlanned()) {
            jobExecution.transitionTo(ACTIVE);
            jobExecutionService.save(jobExecution);
        }
    }

    /**
     * Decides the status of a {@link JobExecution} once a run has ended, meaning it has no PLANNED or ACTIVE tasks left.
     * This is decided under the row lock, so a pause or stop that was still committing when the run ended is taken into
     * account.
     * <ul>
     *     <li>ACTIVE: COMPLETED.</li>
     *     <li>PAUSING: PAUSED when it has PAUSED tasks. Without them all its tasks are done, as it was paused right as its
     *     last tasks finished, so there is nothing left to pause and it is COMPLETED.</li>
     *     <li>Any other status is left alone, for example when the execution was stopped while its last tasks finished.</li>
     * </ul>
     *
     * @param jobDefinitionId the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  the id of the {@link JobExecution}.
     */
    @Transactional
    public void finishJobExecutionRun(final Long jobDefinitionId,
                                      final Long jobExecutionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, jobExecutionId.toString()
        ))) {
            getAndLockByIdForUpdate(jobDefinitionId);
            final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

            if (jobExecution.isActive()) {
                jobExecution.transitionTo(COMPLETED);
            } else if (jobExecution.isPausing() && hasPausedTasks(jobExecutionId)) {
                jobExecution.transitionTo(PAUSED);
            } else if (jobExecution.isPausing()) {
                logger.info("Job execution was paused as its last tasks finished, marking it as completed.");
                jobExecution.transitionTo(COMPLETED);
            } else {
                logger.info("Job execution no longer running, not changing its status.");
                return;
            }

            jobExecutionService.save(jobExecution);
        }
    }

    private boolean hasPausedTasks(final Long jobExecutionId) {
        return taskExecutionService.hasTasksWithStatus(jobExecutionId, List.of(TaskStatus.PAUSED));
    }

    @Transactional
    public void addTaskDefinitionsById(final List<TaskDefinition> taskDefinitions,
                                       final Long jobDefinitionId) {
        final JobDefinition jobDefinition = getById(jobDefinitionId);

        final Set<String> knownUrls = new HashSet<>(taskDefinitionService.getActiveUrlsByJobDefinitionId(jobDefinitionId));
        jobDefinition.addTaskDefinitions(
                taskDefinitions.stream()
                        .filter(taskDefinition -> knownUrls.add(taskDefinition.getUrl().toExternalForm()))
                        .toList()
        );

        save(jobDefinition);
    }

    /**
     * Returns all active {@link TaskDefinition}'s belonging to a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition} to retrieve all active {@link TaskDefinition}'s for.
     * @return all active {@link TaskDefinition}'s
     */
    @Transactional
    public List<TaskDefinition> getActiveTaskDefinitionsById(final Long jobDefinitionId) {
        return taskDefinitionService.getAllActiveByJobDefinitionId(jobDefinitionId);
    }

    /**
     * Checks whether a {@link JobDefinition} exists with a certain name.
     *
     * @param name the name to check for.
     */
    @Transactional
    public boolean existsByName(final String name) {
        return repository.existsByName(name);
    }

    /**
     * Deletes a {@link JobDefinition} with a specified name.
     *
     * @param name the name.
     */
    @Transactional
    public void deleteByName(final String name) {
        repository.deleteByName(name);
    }

    @Transactional
    public String getNameById(final Long id) {
        return getById(id).getName();
    }
}

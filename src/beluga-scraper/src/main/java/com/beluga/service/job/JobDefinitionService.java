package com.beluga.service.job;

import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.logging.CloseableContext;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.persistence.repository.JobDefinitionRepository;
import com.beluga.service.exception.JobDefinitionNotFoundException;
import com.beluga.service.task.TaskDefinitionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URL;
import java.util.*;

import static com.beluga.logging.ContextKeys.JOB_EXECUTION_ID;
import static com.beluga.logging.ContextKeys.JOB_ID;
import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.COMPLETED;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Service
public class JobDefinitionService {

    private final ContextLogger logger;
    private final JobDefinitionRepository repository;
    private final TaskDefinitionService taskDefinitionService;

    public JobDefinitionService(final ContextLogger logger,
                                final JobDefinitionRepository repository,
                                final TaskDefinitionService taskDefinitionService) {
        this.logger = logger;
        this.repository = repository;
        this.taskDefinitionService = taskDefinitionService;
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
    public JobDefinition getByIdForUpdate(final Long id) {
        return repository.findByIdForUpdate(id)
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
        final JobDefinition jobDefinition = getByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);

        if (jobExecution.isPlanned()) {
            jobExecution.transitionTo(ACTIVE);
            repository.save(jobDefinition);
        }
    }

    /**
     * Moves a {@link JobExecution} from ACTIVE to COMPLETED. A PAUSING execution, paused right as its last tasks
     * finished, is completed as well: all its tasks are done, so there is nothing left to pause. Any other status is
     * left alone, for example when the execution was stopped while its last tasks finished.
     *
     * @param jobDefinitionId the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  the id of the {@link JobExecution}.
     */
    @Transactional
    public void completeJobExecution(final Long jobDefinitionId,
                                     final Long jobExecutionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, jobExecutionId.toString()
        ))) {
            final JobDefinition jobDefinition = getByIdForUpdate(jobDefinitionId);
            final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);

            if (jobExecution.isPausing()) {
                logger.info("Job execution was paused as its last tasks finished, marking it as completed.");
            } else if (!jobExecution.isActive()) {
                logger.info("Job execution no longer active, not marking it as completed.");
                return;
            }

            jobExecution.transitionTo(COMPLETED);
            repository.save(jobDefinition);
        }
    }

    /**
     * Moves a {@link JobExecution} from PAUSING to PAUSED, once the tasks that were running when it was paused have
     * finished. Any other status is left alone, for example when the execution was stopped while those tasks finished.
     *
     * @param jobDefinitionId the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  the id of the {@link JobExecution}.
     */
    @Transactional
    public void finishPausingJobExecution(final Long jobDefinitionId,
                                          final Long jobExecutionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, jobExecutionId.toString()
        ))) {
            final JobDefinition jobDefinition = getByIdForUpdate(jobDefinitionId);
            final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);

            if (!jobExecution.isPausing()) {
                logger.info("Job execution is no longer pausing, not marking it as paused.");
                return;
            }

            jobExecution.transitionTo(PAUSED);
            repository.save(jobDefinition);
        }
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

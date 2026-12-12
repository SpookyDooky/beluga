package com.beluga.api.execution.service;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadJobExecutionWithTasksDto;
import com.beluga.api.execution.mapper.ReadJobExecutionMapper;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.execution.service.job.JobExecutorService;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.service.exception.JobAlreadyRunningException;
import com.beluga.service.job.JobDefinitionService;
import com.beluga.service.job.JobService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

import static com.beluga.model.job_definition.JobStatus.*;

@Service
public class ExecutionApiService {

    private final JobDefinitionService jobDefinitionService;
    private final JobService jobService;
    private final JobExecutorService jobExecutorService;
    private final ReadJobExecutionMapper readJobExecutionMapper;

    public ExecutionApiService(final JobDefinitionService jobDefinitionService,
                               final JobService jobService,
                               final JobExecutorService jobExecutorService,
                               final ReadJobExecutionMapper readJobExecutionMapper) {
        this.jobDefinitionService = jobDefinitionService;
        this.jobService = jobService;
        this.jobExecutorService = jobExecutorService;
        this.readJobExecutionMapper = readJobExecutionMapper;
    }

    /**
     * Starts a new {@link JobExecution} of a {@link JobDefinition}.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} to start.
     * @return the new {@link JobExecution}.
     * @throws JobAlreadyRunningException in case the {@link JobDefinition} already has a running {@link JobExecution}.
     */
    @Transactional
    public ReadJobExecutionDto start(final Long jobDefinitionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getByIdForUpdate(jobDefinitionId);

        final Optional<JobExecution> runningExecutionOptional = jobDefinition.findRunningExecution();
        if (runningExecutionOptional.isPresent()) {
            final JobExecution runningExecution = runningExecutionOptional.get();
            throw new JobAlreadyRunningException(
                    jobDefinitionId,
                    runningExecution.getId(),
                    runningExecution.getStatus()
            );
        }

        final Job job = jobService.createJobByJobDefinitionId(jobDefinitionId);
        startExecution(job);

        return readJobExecutionMapper.map(jobDefinition.getExecutionById(job.getId()));
    }

    /**
     * Enqueues the {@link Job} right away, so a pause or stop in this or a later transaction always finds its tasks, and
     * runs it once the transaction has committed, so the executor never reads uncommitted state. On a rollback the
     * enqueued {@link Job} is discarded.
     */
    private void startExecution(final Job job) {
        jobExecutorService.enqueue(job);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(final int status) {
                if (status == STATUS_COMMITTED) {
                    jobExecutorService.execute(job);
                } else {
                    jobExecutorService.discard(job.getId());
                }
            }
        });
    }

    /**
     * Pauses a {@link JobExecution}.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  id of the {@link JobExecution} to pause.
     * @throws JobExecutionNotFoundException       in case the {@link JobDefinition} has no {@link JobExecution} with the id.
     * @throws InvalidJobStatusTransitionException in case the {@link JobExecution} can't be paused in its current status.
     */
    @Transactional
    public void pause(final Long jobDefinitionId,
                      final Long jobExecutionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);

        // PAUSING until the tasks that are already running have finished, then the executor reports it as PAUSED.
        jobExecution.transitionTo(PAUSING);
        jobDefinitionService.save(jobDefinition);

        jobExecutorService.pause(jobExecutionId);
    }

    /**
     * Stops a {@link JobExecution}. The tasks of a pausing or paused {@link JobExecution} are stopped as well, as they are
     * no longer queued.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  id of the {@link JobExecution} to stop.
     * @throws JobExecutionNotFoundException       in case the {@link JobDefinition} has no {@link JobExecution} with the id.
     * @throws InvalidJobStatusTransitionException in case the {@link JobExecution} can't be stopped in its current status.
     */
    @Transactional
    public void stop(final Long jobDefinitionId,
                     final Long jobExecutionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);
        final boolean wasPaused = jobExecution.isPausing() || jobExecution.isPaused();

        jobExecution.transitionTo(STOPPED);
        if (wasPaused) {
            jobExecution.getTasksByStatus(TaskStatus.PAUSED)
                    .forEach(taskExecution -> taskExecution.setStatus(TaskStatus.STOPPED));
        }

        jobDefinitionService.save(jobDefinition);
        jobExecutorService.stop(jobExecutionId);
    }

    /**
     * Resumes a paused {@link JobExecution}.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  id of the {@link JobExecution} to resume.
     * @throws JobExecutionNotFoundException       in case the {@link JobDefinition} has no {@link JobExecution} with the id.
     * @throws InvalidJobStatusTransitionException in case the {@link JobExecution} is not paused.
     */
    @Transactional
    public void resume(final Long jobDefinitionId,
                       final Long jobExecutionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobDefinition.getExecutionById(jobExecutionId);

        if (!jobExecution.isPaused()) {
            throw new InvalidJobStatusTransitionException(
                    jobExecutionId,
                    jobExecution.getStatus(),
                    ACTIVE
            );
        }

        jobExecution.transitionTo(ACTIVE);
        jobDefinitionService.save(jobDefinition);

        final Job job = jobService.createResumedJob(jobExecution);
        startExecution(job);
    }

    /**
     * Finds the latest {@link JobExecution} for a {@link JobDefinition}.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} to retrieve the latest {@link JobExecution} for.
     * @return the latest {@link JobExecution}, empty if there are no {@link JobExecution}'s
     */
    @Transactional
    public Optional<ReadJobExecutionDto> getLatestJobExecution(final Long jobDefinitionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getById(jobDefinitionId);

        return jobDefinition.getMostRecentExecution()
                .map(readJobExecutionMapper::map);
    }

    /**
     * Finds the all {@link JobExecution}'s for a {@link JobDefinition}.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} to retrieve the latest {@link JobExecution} for.
     * @return all {@link JobExecution}'s for a {@link JobDefinition}.
     */
    @Transactional
    public List<ReadJobExecutionDto> getExecutions(final Long jobDefinitionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getById(jobDefinitionId);

        return jobDefinition.getExecutions().stream()
                .map(readJobExecutionMapper::map)
                .toList();
    }

    /**
     * Returns a specific {@link JobExecution} of a {@link JobDefinition} with task information.
     *
     * @param jobDefinitionId id of the {@link JobDefinition}.
     * @param jobExecutionId  id of the {@link JobExecution}
     * @return empty if execution does not exist.
     */
    @Transactional
    public Optional<ReadJobExecutionWithTasksDto> getExecution(final Long jobDefinitionId,
                                                               final Long jobExecutionId) {
        final JobDefinition jobDefinition = jobDefinitionService.getById(jobDefinitionId);

        return jobDefinition.findExecutionById(jobExecutionId)
                .map(readJobExecutionMapper::mapWithTasks);
    }
}

package com.beluga.api.execution.service;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.execution.mapper.ReadJobExecutionMapper;
import com.beluga.api.execution.mapper.ReadTaskExecutionMapper;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.execution.service.job.JobExecutorService;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.service.exception.JobAlreadyRunningException;
import com.beluga.service.job.JobDefinitionService;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.job.JobService;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
    private final JobExecutionService jobExecutionService;
    private final JobService jobService;
    private final JobExecutorService jobExecutorService;
    private final TaskExecutionService taskExecutionService;
    private final ReadJobExecutionMapper readJobExecutionMapper;
    private final ReadTaskExecutionMapper readTaskExecutionMapper;

    public ExecutionApiService(final JobDefinitionService jobDefinitionService,
                               final JobExecutionService jobExecutionService,
                               final JobService jobService,
                               final JobExecutorService jobExecutorService,
                               final TaskExecutionService taskExecutionService,
                               final ReadJobExecutionMapper readJobExecutionMapper,
                               final ReadTaskExecutionMapper readTaskExecutionMapper) {
        this.jobDefinitionService = jobDefinitionService;
        this.jobExecutionService = jobExecutionService;
        this.jobService = jobService;
        this.jobExecutorService = jobExecutorService;
        this.taskExecutionService = taskExecutionService;
        this.readJobExecutionMapper = readJobExecutionMapper;
        this.readTaskExecutionMapper = readTaskExecutionMapper;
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
        final JobDefinition jobDefinition = jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId);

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
     * Runs the {@link Job} once the transaction has committed, so the run sees the tasks it has to claim.
     */
    private void startExecution(final Job job) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                jobExecutorService.execute(job);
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
        jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

        // Account for in-flight active tasks, will be transitioned to PAUSED by the JobRunEndedEvent once they are done.
        jobExecution.transitionTo(PAUSING);
        jobExecutionService.save(jobExecution);

        taskExecutionService.setStatusByJobExecutionId(
                jobExecutionId,
                List.of(TaskStatus.PLANNED),
                TaskStatus.PAUSED
        );
    }

    /**
     * Stops a {@link JobExecution}, together with its planned and paused tasks.
     *
     * @param jobDefinitionId id of the {@link JobDefinition} the {@link JobExecution} belongs to.
     * @param jobExecutionId  id of the {@link JobExecution} to stop.
     * @throws JobExecutionNotFoundException       in case the {@link JobDefinition} has no {@link JobExecution} with the id.
     * @throws InvalidJobStatusTransitionException in case the {@link JobExecution} can't be stopped in its current status.
     */
    @Transactional
    public void stop(final Long jobDefinitionId,
                     final Long jobExecutionId) {
        jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

        jobExecution.transitionTo(STOPPED);
        jobExecutionService.save(jobExecution);

        taskExecutionService.setStatusByJobExecutionId(
                jobExecutionId,
                List.of(TaskStatus.PLANNED, TaskStatus.PAUSED),
                TaskStatus.STOPPED
        );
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
        jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId);
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

        if (!jobExecution.isPaused()) {
            throw new InvalidJobStatusTransitionException(
                    jobExecutionId,
                    jobExecution.getStatus(),
                    ACTIVE
            );
        }

        jobExecution.transitionTo(ACTIVE);
        jobExecutionService.save(jobExecution);

        taskExecutionService.setStatusByJobExecutionId(
                jobExecutionId,
                List.of(TaskStatus.PAUSED),
                TaskStatus.PLANNED
        );

        final Job job = jobService.createJob(jobExecution);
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
    public ReadJobExecutionDto getExecution(final Long jobDefinitionId,
                                                               final Long jobExecutionId) {
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);
        return readJobExecutionMapper.map(jobExecution);
    }

    /**
     * Returns a page of the tasks of a {@link JobExecution}, ordered by id so that the pages don't overlap.
     *
     * @param jobDefinitionId id of the {@link JobDefinition}.
     * @param jobExecutionId  id of the {@link JobExecution}.
     * @param page            index of the page, starting at 0.
     * @param pageSize        number of tasks per page.
     * @return the page of tasks.
     * @throws JobExecutionNotFoundException in case the {@link JobDefinition} has no {@link JobExecution} with the id.
     */
    @Transactional
    public Page<ReadTaskExecutionDto> getTaskExecutions(final Long jobDefinitionId,
                                                        final Long jobExecutionId,
                                                        final int page,
                                                        final int pageSize) {
        final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

        return taskExecutionService.findByJobExecutionPaged(
                jobExecution,
                PageRequest.of(page, pageSize, Sort.by("id"))
        ).map(readTaskExecutionMapper::map);
    }
}

package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobRunEndedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.execution.service.worker.Worker;
import com.beluga.execution.service.worker.rate_limiting.JitterRateLimiter;
import com.beluga.logging.ContextLogger;
import com.beluga.mapper.task.TaskMapper;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Deque;
import java.util.LinkedList;
import java.util.List;

/**
 * Runs the {@link Job}'s of {@link JobDefinition}'s. A run claims the PLANNED tasks of its execution from the database in
 * batches of about a tenth of a second of its rate, and hands them one by one to a {@link Worker} at the configured rate.
 * <p>
 * Pausing or stopping changes the PLANNED tasks in the database, so the run finds nothing more to claim and ends once
 * its ACTIVE tasks have finished. Tasks already claimed are still dispatched, so a pause or stop takes effect at most one
 * batch later.
 */
@Service
public class JobExecutorService {

    private static final int MIN_BATCH_SIZE = 1;
    private static final int MAX_BATCH_SIZE = 250;

    private static final double SECONDS_OF_TASKS_PER_CLAIM = 0.1;

    private final ContextLogger logger;
    private final ApplicationEventPublisher eventPublisher;
    private final Worker worker;
    private final TaskExecutionService taskExecutionService;
    private final TaskMapper taskMapper;

    public JobExecutorService(final ContextLogger logger,
                              final ApplicationEventPublisher eventPublisher,
                              final Worker worker,
                              final TaskExecutionService taskExecutionService,
                              final TaskMapper taskMapper) {
        this.logger = logger;
        this.eventPublisher = eventPublisher;
        this.worker = worker;
        this.taskExecutionService = taskExecutionService;
        this.taskMapper = taskMapper;
    }

    /**
     * Runs a {@link Job} until its execution has no PLANNED tasks left and all tasks it started have finished.
     * <p>
     * Call this only after the transaction that created, resumed or recovered the execution has committed, so the run
     * sees its tasks.
     *
     * @param job the {@link Job} to run.
     */
    @Async
    public void execute(final Job job) {
        logger.info("Executing job");

        eventPublisher.publishEvent(new JobStartedEvent(job.getJobDefinitionId(), job.getId()));

        final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(job.getExecutionConfiguration().getTasksPerSecond());
        dispatchTasks(
                job,
                jitterRateLimiter,
                calculateBatchSize(job.getExecutionConfiguration().getTasksPerSecond())
        );
        waitForAllTasksToFinish(job.getId());

        eventPublisher.publishEvent(new JobRunEndedEvent(job.getJobDefinitionId(), job.getId()));
    }

    private int calculateBatchSize(final double rate) {
        final long tasksPerClaim = (long) Math.ceil(rate * SECONDS_OF_TASKS_PER_CLAIM);
        return Math.clamp(tasksPerClaim, MIN_BATCH_SIZE, MAX_BATCH_SIZE);
    }

    private void dispatchTasks(final Job job,
                               final JitterRateLimiter rateLimiter,
                               final int batchSize) {
        final Deque<ClaimedTask> claimedTasks = new LinkedList<>();

        while (true) {
            // At a low rate the wait for a permit is long. With no claimed task left, it ends early once a pause or stop
            // has left no PLANNED task. Claimed tasks are ACTIVE, so they are always dispatched.
            if (!rateLimiter.acquire(() -> !claimedTasks.isEmpty() || hasPlannedTasks(job.getId()))) {
                return;
            }

            // Claim only after the wait, so a pause or stop during the wait never leaves a claimed task behind
            if (claimedTasks.isEmpty()) {
                claimedTasks.addAll(taskExecutionService.claimNextPlannedTasks(
                        job.getId(),
                        batchSize
                ));

                if (claimedTasks.isEmpty()) {
                    return;
                }
            }

            worker.execute(taskMapper.map(job, claimedTasks.removeFirst()));
        }
    }

    private boolean hasPlannedTasks(final Long jobId) {
        return taskExecutionService.hasTasksWithStatus(jobId, List.of(TaskStatus.PLANNED));
    }

    private void waitForAllTasksToFinish(final Long jobId) {
        while (taskExecutionService.hasTasksWithStatus(jobId, List.of(TaskStatus.ACTIVE))) {
            try {
                Thread.sleep(100);
            } catch (final InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}

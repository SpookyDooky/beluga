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

import java.util.List;
import java.util.Optional;

/**
 * Runs the {@link Job}'s of {@link JobDefinition}'s. A run claims the PLANNED tasks of its execution from the database one
 * at a time, at the configured rate, and hands each to a {@link Worker}.
 * <p>
 * Pausing or stopping an execution changes the status of its PLANNED tasks in the database, so the run finds no more
 * tasks to claim and ends once the tasks it already handed out have finished. Whether they have finished is read from
 * the database as well: a claimed task is ACTIVE until its worker sets it to COMPLETED or FAILED, so no run state is kept
 * in memory.
 */
@Service
public class JobExecutorService {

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
        dispatchTasks(job, jitterRateLimiter);
        waitForAllTasksToFinish(job.getId());

        eventPublisher.publishEvent(new JobRunEndedEvent(job.getJobDefinitionId(), job.getId()));
    }

    private void dispatchTasks(final Job job,
                               final JitterRateLimiter rateLimiter) {
        while (true) {
            // At a low rate the wait between claims is long. It ends early once a pause or stop has left no PLANNED task,
            // so the run ends without waiting out the rest of the interval.
            if (!rateLimiter.acquire(() -> hasPlannedTasks(job.getId()))) {
                return;
            }

            final Optional<ClaimedTask> claimedTaskOptional = taskExecutionService.claimNextPlannedTask(job.getId());
            if (claimedTaskOptional.isEmpty()) {
                return;
            }

            worker.execute(taskMapper.map(job, claimedTaskOptional.get()));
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

package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobFinishedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.event.task.TaskCompletedEvent;
import com.beluga.execution.event.task.TaskFailedEvent;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.service.worker.Worker;
import com.beluga.execution.service.worker.rate_limiting.JitterRateLimiter;
import com.beluga.logging.ContextLogger;
import com.beluga.mapper.task.TaskMapper;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs the {@link Job}'s of {@link JobDefinition}'s. A run claims the PLANNED tasks of its execution from the database one
 * at a time, at the configured rate, and hands each to a {@link Worker}.
 * <p>
 * Pausing or stopping an execution changes the status of its PLANNED tasks in the database, so the run finds no more
 * tasks to claim and ends once the tasks it already handed out have finished.
 */
@Service
public class JobExecutorService {

    private final ContextLogger logger;
    private final ApplicationEventPublisher eventPublisher;
    private final Worker worker;
    private final TaskExecutionService taskExecutionService;
    private final TaskMapper taskMapper;

    private final Map<Long, AtomicInteger> jobActiveTasks = new ConcurrentHashMap<>();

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

        jobActiveTasks.put(job.getId(), new AtomicInteger(0));
        eventPublisher.publishEvent(new JobStartedEvent(job.getJobDefinitionId(), job.getId()));

        final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(job.getExecutionConfiguration().getTasksPerSecond());
        dispatchTasks(job, jitterRateLimiter);

        waitForAllTasksToFinish(job.getId());

        // Removed before the run is reported as finished: that can make the execution PAUSED, after which a resume
        // starts a new run of the same execution with its own counter.
        jobActiveTasks.remove(job.getId());
        eventPublisher.publishEvent(new JobFinishedEvent(job.getJobDefinitionId(), job.getId()));
    }

    private void dispatchTasks(final Job job,
                               final JitterRateLimiter rateLimiter) {
        while (true) {
            rateLimiter.acquire();

            final Optional<ClaimedTask> claimedTaskOptional = taskExecutionService.claimNextPlannedTask(job.getId());
            if (claimedTaskOptional.isEmpty()) {
                return;
            }

            jobActiveTasks.get(job.getId()).incrementAndGet();
            worker.execute(taskMapper.map(job, claimedTaskOptional.get()));
        }
    }

    private void waitForAllTasksToFinish(final Long jobId) {
        while (jobActiveTasks.get(jobId).get() != 0) {
            try {
                Thread.sleep(100);
            } catch (final InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    @Async
    @EventListener
    public void onTaskCompletedEvent(final TaskCompletedEvent event) {
        jobActiveTasks.get(event.getJobId()).decrementAndGet();
    }

    @Async
    @EventListener
    public void onTaskFailedEvent(final TaskFailedEvent event) {
        jobActiveTasks.get(event.getJobId()).decrementAndGet();
    }
}

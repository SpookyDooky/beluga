package com.beluga.execution.service.job;

import com.beluga.execution.event.job.JobFinishedEvent;
import com.beluga.execution.event.job.JobInterruptedEvent;
import com.beluga.execution.event.job.JobStartedEvent;
import com.beluga.execution.event.task.TaskCompletedEvent;
import com.beluga.execution.event.task.TaskFailedEvent;
import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.service.task.JobTaskQueue;
import com.beluga.execution.service.worker.Worker;
import com.beluga.execution.service.worker.rate_limiting.JitterRateLimiter;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static com.beluga.execution.model.task.TaskStatus.PAUSED;
import static com.beluga.execution.model.task.TaskStatus.STOPPED;

/**
 * This service takes care of starting the correct amount of {@link Worker}'s for each {@link JobDefinition}.
 * Furthermore, for each {@link JobDefinition} it also places all tasks in the {@link JobTaskQueue}.
 */
@Service
public class JobExecutorService {

    private final ContextLogger logger;
    private final JobTaskQueue jobTaskQueue;
    private final ApplicationEventPublisher eventPublisher;
    private final Worker worker;
    private final TaskExecutionService taskExecutionService;

    private final Map<Long, Job> jobIdJobMap = new ConcurrentHashMap<>();
    private final Map<Long, AtomicInteger> jobActiveTasks = new ConcurrentHashMap<>();
    private final Set<Long> interruptedJobs = ConcurrentHashMap.newKeySet();

    public JobExecutorService(final ContextLogger logger,
                              final JobTaskQueue jobTaskQueue,
                              final ApplicationEventPublisher eventPublisher,
                              final Worker worker,
                              final TaskExecutionService taskExecutionService) {
        this.logger = logger;
        this.jobTaskQueue = jobTaskQueue;
        this.eventPublisher = eventPublisher;
        this.worker = worker;
        this.taskExecutionService = taskExecutionService;
    }

    /**
     * Registers a {@link Job} and places all its tasks in the {@link JobTaskQueue}, without running it yet.
     * <p>
     * Call this inside the transaction that starts or resumes the {@link Job}, so a pause or stop that comes in afterwards
     * always finds its tasks and can interrupt it, even before {@link #execute(Job)} runs.
     *
     * @param job the {@link Job} to register.
     */
    public void enqueue(final Job job) {
        job.getTasks().forEach(jobTaskQueue::offerTask);
        job.getTasks().clear();

        jobIdJobMap.put(job.getId(), job);
        jobActiveTasks.put(job.getId(), new AtomicInteger(0));
    }

    /**
     * Runs a {@link Job} that has been registered with {@link #enqueue(Job)}.
     * When the {@link Job} was paused or stopped between {@link #enqueue(Job)} and this method running, it is not ran.
     *
     * @param job the {@link Job} to run.
     * @throws IllegalStateException in case the {@link Job} has not been registered with {@link #enqueue(Job)}.
     */
    @Async
    public void execute(final Job job) {
        if (!jobIdJobMap.containsKey(job.getId())) {
            throw new IllegalStateException("Job " + job.getId() + " has to be enqueued before it can be executed.");
        } else if (interruptedJobs.contains(job.getId())) {
            logger.info("Not executing job, it was interrupted before it started.");
            eventPublisher.publishEvent(new JobInterruptedEvent(job.getJobDefinitionId(), job.getId()));
            removeJob(job.getId());
            return;
        }

        logger.info("Executing job");

        eventPublisher.publishEvent(new JobStartedEvent(job.getJobDefinitionId(), job.getId()));

        final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(job.getExecutionConfiguration().getTasksPerSecond());
        execute(job.getId(), jitterRateLimiter);
    }

    private void execute(final Long jobId,
                         final JitterRateLimiter rateLimiter) {
        while (!jobTaskQueue.isQueueEmpty(jobId)) {
            rateLimiter.acquire();

            jobTaskQueue.pollTask(jobId)
                    .ifPresent(task -> {
                        jobActiveTasks.get(jobId).incrementAndGet();
                        worker.execute(task);
                    });
        }

        waitForAllTasksToFinish(jobId);
    }

    private void waitForAllTasksToFinish(final Long jobId) {
        while (jobActiveTasks.get(jobId).get() != 0) {
            try {
                Thread.sleep(100);
            } catch (final InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }

        // An interrupted job is not finished, but it no longer has any tasks running.
        if (interruptedJobs.remove(jobId)) {
            eventPublisher.publishEvent(new JobInterruptedEvent(
                    jobIdJobMap.get(jobId).getJobDefinitionId(),
                    jobId
            ));
        } else {
            eventPublisher.publishEvent(new JobFinishedEvent(
                    jobIdJobMap.get(jobId).getJobDefinitionId(),
                    jobId
            ));
        }

        removeJob(jobId);
    }

    private void removeJob(final Long jobId) {
        interruptedJobs.remove(jobId);
        jobIdJobMap.remove(jobId);
        jobActiveTasks.remove(jobId);
    }

    /**
     * Removes a {@link Job} that has been registered with {@link #enqueue(Job)} but will never be executed, for example
     * because the transaction that registered it was rolled back. The statuses of its tasks are not changed.
     *
     * @param jobId the id of the {@link Job}.
     */
    public void discard(final Long jobId) {
        jobTaskQueue.clearTasks(jobId);
        removeJob(jobId);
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

    /**
     * Stops a running {@link Job}, and takes care of changing the status of all remaining tasks.
     *
     * @param jobId the id of the {@link Job}.
     */
    public void stop(final Long jobId) {
        markAsInterrupted(jobId);
        jobTaskQueue.clearTasks(jobId)
                .ifPresent(remainingTasks -> remainingTasks
                        .stream()
                        .map(Task::getId)
                        .forEach(taskId -> taskExecutionService.setStatusById(taskId, STOPPED))
                );
    }

    /**
     * Pauses a running {@link Job}, and takes care of pausing all the remaining tasks.
     *
     * @param jobId the id of the {@link Job}.
     */
    public void pause(final Long jobId) {
        markAsInterrupted(jobId);
        jobTaskQueue.clearTasks(jobId)
                .ifPresent(remainingTasks -> remainingTasks
                        .stream()
                        .map(Task::getId)
                        .forEach(taskId -> taskExecutionService.setStatusById(taskId, PAUSED))
                );
    }

    /**
     * Only marks a {@link Job} that has been registered, meaning it has been enqueued and has not finished yet, as otherwise no
     * run would clear the mark and the next run of this {@link Job} would not report that it finished.
     * <br><br>
     * A mark set between {@link #enqueue(Job)} and {@link #execute(Job)} makes {@link #execute(Job)} skip the run.
     */
    private void markAsInterrupted(final Long jobId) {
        if (jobIdJobMap.containsKey(jobId)) {
            interruptedJobs.add(jobId);
        }
    }
}

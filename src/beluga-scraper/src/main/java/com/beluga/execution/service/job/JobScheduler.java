package com.beluga.execution.service.job;

import com.beluga.execution.model.job.Job;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.job.JobService;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static com.beluga.model.job_definition.JobStatus.PAUSING;
import static com.beluga.model.job_definition.JobStatus.PLANNED;

/**
 * Schedules the {@link Job}'s that need to run when the application starts.
 */
@Service
public class JobScheduler {

    private final JobExecutionService jobExecutionService;
    private final JobService jobService;
    private final JobExecutorService jobExecutorService;
    private final TaskExecutionService taskExecutionService;

    public JobScheduler(final JobExecutionService jobExecutionService,
                        final JobService jobService,
                        final JobExecutorService jobExecutorService,
                        final TaskExecutionService taskExecutionService) {
        this.jobExecutionService = jobExecutionService;
        this.jobService = jobService;
        this.jobExecutorService = jobExecutorService;
        this.taskExecutionService = taskExecutionService;
    }

    /**
     * Continues the {@link Job}'s that had not finished when the application stopped. Their tasks that were running were
     * cut off, so they are planned again. The {@link Job}'s run once this transaction has committed, so they see those
     * tasks.
     */
    @Async
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void startOutstandingJobs() {
        finishPausingJobs();

        final List<Job> jobs = jobExecutionService.findAllByStatus(List.of(
                        PLANNED,
                        ACTIVE
                )).stream()
                .map(jobExecution -> {
                    taskExecutionService.setStatusByJobExecutionId(
                            jobExecution.getId(),
                            List.of(TaskStatus.ACTIVE),
                            TaskStatus.PLANNED
                    );

                    return jobService.createJob(jobExecution);
                }).toList();

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                jobs.forEach(jobExecutorService::execute);
            }
        });
    }

    /**
     * A PAUSING execution was waiting for its running tasks to finish when the application stopped. Those tasks were cut
     * off, so they are paused again, to run when the execution is resumed, and the execution becomes PAUSED.
     */
    private void finishPausingJobs() {
        jobExecutionService.findAllByStatus(List.of(PAUSING))
                .forEach(jobExecution -> {
                    taskExecutionService.setStatusByJobExecutionId(jobExecution.getId(), List.of(TaskStatus.ACTIVE), TaskStatus.PAUSED);
                    jobExecution.transitionTo(PAUSED);
                });
    }
}

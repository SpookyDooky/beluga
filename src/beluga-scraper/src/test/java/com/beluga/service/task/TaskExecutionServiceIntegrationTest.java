package com.beluga.service.task;

import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.task.dto.PatchTaskDto;
import com.beluga.api.task.dto.UpdateTaskDto;
import com.beluga.execution.model.task.ClaimedTask;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.integration_test.BaseIntegrationTest;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.persistence.repository.JobDefinitionRepository;
import com.beluga.persistence.repository.JobExecutionRepository;
import com.beluga.persistence.repository.TaskDefinitionRepository;
import com.beluga.persistence.repository.TaskExecutionRepository;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.service.job.JobDefinitionService;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.beluga.execution.model.task.TaskStatus.ACTIVE;
import static com.beluga.execution.model.task.TaskStatus.COMPLETED;
import static com.beluga.execution.model.task.TaskStatus.PAUSED;
import static com.beluga.execution.model.task.TaskStatus.PLANNED;
import static com.beluga.model.job_definition.JobStatus.STOPPED;
import static com.beluga.properties.persistence.PersistenceType.POSTGRESQL;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the task execution queries against the real databases. The job executions are created directly in the
 * STOPPED status, so no execution is ever started and the executor never touches the tasks.
 */
@AutoConfigureMockMvc
public class TaskExecutionServiceIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private BelugaScraperProperties belugaScraperProperties;
    @Autowired
    private TaskExecutionService taskExecutionService;
    @Autowired
    private TaskExecutionRepository taskExecutionRepository;
    @Autowired
    private JobDefinitionService jobDefinitionService;
    @Autowired
    private TaskDefinitionRepository taskDefinitionRepository;
    @Autowired
    private JobExecutionRepository jobExecutionRepository;
    @Autowired
    private JobDefinitionRepository jobDefinitionRepository;

    @TestTemplate
    void shouldCreatePlannedTasksForActiveTaskDefinitionsOnly() throws Exception {
        final URL firstUrl = URI.create("https://some.host.com/1").toURL();
        final URL secondUrl = URI.create("https://some.host.com/2").toURL();
        final URL removedUrl = URI.create("https://some.host.com/3").toURL();
        final Long jobDefinitionId = createJobWithTasks(List.of(firstUrl, secondUrl, removedUrl));

        removeTasks(jobDefinitionId, List.of(removedUrl));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);

        final Integer created = transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);
        assertEquals(2, created);
        assertEquals(2, taskExecutions.size());
        assertTrue(taskExecutions.stream().allMatch(taskExecution -> taskExecution.getStatus() == PLANNED));
        assertEquals(
                List.of(firstUrl.toString(), secondUrl.toString()),
                taskExecutions.stream().map(taskExecution -> taskExecution.getTaskDefinition().getUrl().toString()).sorted().toList()
        );
    }

    @TestTemplate
    void shouldClaimPlannedTasksInIdOrder() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL(),
                URI.create("https://some.host.com/3").toURL()
        ));

        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        final ClaimedTask first = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();
        final ClaimedTask second = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();
        final ClaimedTask third = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();

        assertEquals(taskExecutions.get(0).getId(), first.id());
        assertEquals(taskExecutions.get(1).getId(), second.id());
        assertEquals(taskExecutions.get(2).getId(), third.id());
        assertEquals(taskExecutions.get(0).getTaskDefinition().getUrl().toString(), first.url().toString());
    }

    @TestTemplate
    void shouldPersistActiveStatusOfClaimedTask() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL()
        ));

        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        final ClaimedTask claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();

        assertEquals(
                ACTIVE,
                taskExecutionRepository.findById(claimed.id())
                        .orElseThrow()
                        .getStatus()
        );
    }

    @TestTemplate
    void shouldNotClaimTaskWhenNoPlannedTaskIsLeft() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL()
        ));

        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        // Claim first task
        taskExecutionService.claimNextPlannedTask(jobExecutionId)
                .orElseThrow();

        final Optional<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId);

        assertTrue(claimed.isEmpty());
    }

    @TestTemplate
    void shouldSkipTasksThatAreNotPlannedWhenClaiming() throws Exception {
        // Create job with planned tasks
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        // Set one task to COMPLETED
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);
        transactionTemplate.executeWithoutResult(status -> taskExecutionRepository.updateStatusById(taskExecutions.get(0).getId(), COMPLETED));

        final ClaimedTask claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();

        assertEquals(taskExecutions.get(1).getId(), claimed.id());
    }

    @TestTemplate
    void shouldOnlyClaimTasksOfTheJobExecution() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        final Long otherJobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(otherJobExecutionId, jobDefinitionId));

        final Optional<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId);

        assertTrue(claimed.isEmpty());
        assertEquals(PLANNED, findTaskExecutions(otherJobExecutionId).getFirst().getStatus());
    }

    @TestTemplate
    void shouldClaimUpToMaxPlannedTasksInIdOrder() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL(),
                URI.create("https://some.host.com/3").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        final List<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 2);

        assertEquals(
                List.of(
                        taskExecutions.get(0).getId(),
                        taskExecutions.get(1).getId()
                ),
                claimed.stream().map(ClaimedTask::id).toList()
        );
        assertEquals(
                List.of(
                        taskExecutions.get(0).getTaskDefinition().getUrl().toString(),
                        taskExecutions.get(1).getTaskDefinition().getUrl().toString()
                ),
                claimed.stream().map(claimedTask -> claimedTask.url().toString()).toList()
        );
        assertEquals(
                List.of(
                        ACTIVE,
                        ACTIVE,
                        PLANNED
                ),
                findTaskExecutions(jobExecutionId).stream().map(TaskExecution::getStatus).toList()
        );
    }

    @TestTemplate
    void shouldClaimRemainingPlannedTasksWhenFewerThanMaxAreLeft() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        final List<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 5);

        assertEquals(2, claimed.size());
        assertTrue(taskExecutionService.claimNextPlannedTasks(jobExecutionId, 5).isEmpty());
    }

    @TestTemplate
    void shouldSkipTasksThatAreNotPlannedWhenClaimingMultiple() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL(),
                URI.create("https://some.host.com/3").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        // Set the middle task to COMPLETED
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);
        transactionTemplate.executeWithoutResult(status -> taskExecutionRepository.updateStatusById(taskExecutions.get(1).getId(), COMPLETED));

        final List<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 3);

        assertEquals(
                List.of(taskExecutions.get(0).getId(), taskExecutions.get(2).getId()),
                claimed.stream().map(ClaimedTask::id).toList()
        );
        assertEquals(COMPLETED, taskExecutionRepository.findById(taskExecutions.get(1).getId()).orElseThrow().getStatus());
    }

    @TestTemplate
    void shouldOnlyClaimTasksOfTheJobExecutionWhenClaimingMultiple() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        final Long otherJobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(otherJobExecutionId, jobDefinitionId));

        final List<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 5);

        assertTrue(claimed.isEmpty());
        assertEquals(PLANNED, findTaskExecutions(otherJobExecutionId).getFirst().getStatus());
    }

    /**
     * A background claim can overlap with another claim of the same job: it must skip the rows the other claim holds
     * locked instead of waiting or claiming them twice. Only PostgreSQL has row locks.
     */
    @TestTemplate
    void shouldClaimNextTasksWhileAnotherClaimHoldsItsLocks() throws Exception {
        assumeTrue(belugaScraperProperties.getPersistence().getType() == POSTGRESQL);

        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL(),
                URI.create("https://some.host.com/3").toURL(),
                URI.create("https://some.host.com/4").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        // Keep the first claim's transaction, and so its row locks, open until release is counted down
        final CountDownLatch locked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CompletableFuture<List<ClaimedTask>> firstClaim = CompletableFuture.supplyAsync(() -> transactionTemplate.execute(status -> {
            final List<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTasks(jobExecutionId, 2);
            locked.countDown();
            awaitRelease(release);
            return claimed;
        }));
        assertTrue(locked.await(10, TimeUnit.SECONDS));

        final CompletableFuture<List<ClaimedTask>> secondClaim = CompletableFuture.supplyAsync(() -> taskExecutionService.claimNextPlannedTasks(jobExecutionId, 2));
        final List<ClaimedTask> secondClaimed;
        try {
            secondClaimed = secondClaim.get(5, TimeUnit.SECONDS);
        } finally {
            release.countDown();
        }

        assertEquals(
                List.of(taskExecutions.get(0).getId(), taskExecutions.get(1).getId()),
                firstClaim.get(10, TimeUnit.SECONDS).stream().map(ClaimedTask::id).toList()
        );
        assertEquals(
                List.of(taskExecutions.get(2).getId(), taskExecutions.get(3).getId()),
                secondClaimed.stream().map(ClaimedTask::id).toList()
        );
    }

    /**
     * A claim must skip the row another claim holds locked and take the next planned task, instead of waiting for the
     * lock. Only PostgreSQL has row locks: SQLite runs every transaction one at a time on a single connection.
     */
    @TestTemplate
    void shouldClaimNextTaskWhileAnotherClaimHoldsItsLock() throws Exception {
        // Only run this test for PostgreSQL
        assumeTrue(belugaScraperProperties.getPersistence().getType() == POSTGRESQL);

        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL()
        ));

        // Create planned tasks
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        final CountDownLatch locked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CompletableFuture<ClaimedTask> firstClaim = CompletableFuture.supplyAsync(() -> transactionTemplate.execute(status -> {
            final ClaimedTask claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId).orElseThrow();
            locked.countDown();
            awaitRelease(release);
            return claimed;
        }));
        assertTrue(locked.await(10, TimeUnit.SECONDS));

        final CompletableFuture<Optional<ClaimedTask>> secondClaim = CompletableFuture.supplyAsync(() -> taskExecutionService.claimNextPlannedTask(jobExecutionId));
        final Optional<ClaimedTask> secondClaimed;
        try {
            secondClaimed = secondClaim.get(5, TimeUnit.SECONDS);
        } finally {
            release.countDown();
        }

        assertEquals(taskExecutions.get(0).getId(), firstClaim.get(10, TimeUnit.SECONDS).id());
        assertEquals(taskExecutions.get(1).getId(), secondClaimed.orElseThrow().id());
    }

    /**
     * A claim must not skip a task whose job definition is locked, as pause, resume and stop do. Only PostgreSQL has
     * row locks.
     */
    @TestTemplate
    @Timeout(30)
    void shouldNotSkipTaskWhenItsJobDefinitionIsLocked() throws Exception {
        assumeTrue(belugaScraperProperties.getPersistence().getType() == POSTGRESQL);
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        // Keep the job definition locked in another transaction until release is counted down
        final CountDownLatch locked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CompletableFuture<Void> jobDefinitionLock = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
            jobDefinitionService.getAndLockByIdForUpdate(jobDefinitionId);
            locked.countDown();
            awaitRelease(release);
        }));
        locked.await();

        final Optional<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId);
        release.countDown();
        jobDefinitionLock.get();

        assertEquals(Optional.of(taskExecutions.getFirst().getId()), claimed.map(ClaimedTask::id));
    }

    /**
     * A claim must not skip a task whose task definition is locked, as an update of the job's tasks does. Only
     * PostgreSQL has row locks.
     */
    @TestTemplate
    @Timeout(30)
    void shouldNotSkipTaskWhenItsTaskDefinitionIsLocked() throws Exception {
        assumeTrue(belugaScraperProperties.getPersistence().getType() == POSTGRESQL);
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);

        // Keep the task definition locked in another transaction until release is counted down. Deactivating it, as an
        // update of the job's tasks does when its url is no longer in the new urls, locks its row.
        final CountDownLatch locked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CompletableFuture<Void> taskDefinitionLock = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(status -> {
            taskDefinitionRepository.setActiveFalseByJobDefinitionIdAndUrlNotInUrls(jobDefinitionId, Set.of("https://some.other.host.com"));
            locked.countDown();
            awaitRelease(release);
        }));
        locked.await();

        final Optional<ClaimedTask> claimed = taskExecutionService.claimNextPlannedTask(jobExecutionId);
        release.countDown();
        taskDefinitionLock.get();

        assertEquals(Optional.of(taskExecutions.getFirst().getId()), claimed.map(ClaimedTask::id));
    }

    @TestTemplate
    void shouldSetStatusOfMatchingTasksOfTheJobExecutionOnly() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(
                URI.create("https://some.host.com/1").toURL(),
                URI.create("https://some.host.com/2").toURL(),
                URI.create("https://some.host.com/3").toURL()
        ));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        final Long otherJobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(otherJobExecutionId, jobDefinitionId));
        final List<TaskExecution> taskExecutions = findTaskExecutions(jobExecutionId);
        transactionTemplate.executeWithoutResult(status -> taskExecutionRepository.updateStatusById(taskExecutions.get(0).getId(), ACTIVE));
        transactionTemplate.executeWithoutResult(status -> taskExecutionRepository.updateStatusById(taskExecutions.get(1).getId(), COMPLETED));

        transactionTemplate.executeWithoutResult(status -> taskExecutionService.setStatusByJobExecutionId(jobExecutionId, List.of(PLANNED), PAUSED));

        assertEquals(List.of(ACTIVE, COMPLETED, PAUSED), findTaskStatuses(jobExecutionId));
        assertEquals(List.of(PLANNED, PLANNED, PLANNED), findTaskStatuses(otherJobExecutionId));
    }

    @TestTemplate
    void shouldHaveTasksWithStatus() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));

        assertTrue(taskExecutionService.hasTasksWithStatus(jobExecutionId, List.of(PLANNED, PAUSED)));
    }

    @TestTemplate
    void shouldNotHaveTasksWithStatus() throws Exception {
        final Long jobDefinitionId = createJobWithTasks(List.of(URI.create("https://some.host.com/1").toURL()));
        final Long jobExecutionId = createJobExecution(jobDefinitionId);
        final Long otherJobExecutionId = createJobExecution(jobDefinitionId);
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(jobExecutionId, jobDefinitionId));
        transactionTemplate.execute(status -> taskExecutionService.createPlannedTasks(otherJobExecutionId, jobDefinitionId));

        assertFalse(taskExecutionService.hasTasksWithStatus(jobExecutionId, List.of(ACTIVE, PAUSED)));
    }

    private void awaitRelease(final CountDownLatch release) {
        try {
            assertTrue(release.await(10, TimeUnit.SECONDS));
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private Long createJobWithTasks(final List<URL> urls) throws Exception {
        final WriteJobDefinitionDto writeJobDefinitionDto = Instancio.create(WriteJobDefinitionDto.class);
        final MvcResult result = mvc.perform(post("/jobs")
                .content(objectMapper.writeValueAsString(writeJobDefinitionDto))
                .contentType(APPLICATION_JSON)
        ).andExpect(status().isOk()).andReturn();
        final ReadJobDefinitionDto jobDefinition = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobDefinitionDto.class);

        final UpdateTaskDto updateTaskDto = Instancio.of(UpdateTaskDto.class)
                .set(field(UpdateTaskDto::getUrls), urls)
                .create();
        mvc.perform(put("/jobs/" + jobDefinition.getId() + "/tasks")
                .content(objectMapper.writeValueAsString(updateTaskDto))
                .contentType(APPLICATION_JSON)
        ).andExpect(status().isOk());

        return jobDefinition.getId();
    }

    private void removeTasks(final Long jobDefinitionId,
                             final List<URL> urls) throws Exception {
        final PatchTaskDto patchTaskDto = Instancio.of(PatchTaskDto.class)
                .set(field(PatchTaskDto::getAdd), List.of())
                .set(field(PatchTaskDto::getRemove), urls)
                .create();
        mvc.perform(patch("/jobs/" + jobDefinitionId + "/tasks")
                .content(objectMapper.writeValueAsString(patchTaskDto))
                .contentType(APPLICATION_JSON)
        ).andExpect(status().isOk());
    }

    private Long createJobExecution(final Long jobDefinitionId) {
        final JobDefinition jobDefinition = jobDefinitionRepository.findById(jobDefinitionId).orElseThrow();
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .ignore(field(JobExecution::getId))
                .set(field(JobExecution::getTasks), new ArrayList<>())
                .set(field(JobExecution::getStatus), STOPPED)
                .set(field(JobExecution::getJobDefinition), jobDefinition)
                .create();

        return jobExecutionRepository.save(jobExecution).getId();
    }

    private List<TaskExecution> findTaskExecutions(final Long jobExecutionId) {
        return taskExecutionRepository.findAll().stream()
                .filter(taskExecution -> taskExecution.getJobExecution().getId().equals(jobExecutionId))
                .sorted(Comparator.comparing(TaskExecution::getId))
                .toList();
    }

    private List<TaskStatus> findTaskStatuses(final Long jobExecutionId) {
        return findTaskExecutions(jobExecutionId).stream()
                .map(TaskExecution::getStatus)
                .toList();
    }
}

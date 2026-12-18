package com.beluga.api.execution.controller;

import com.beluga.api.exception.dto.ErrorResponseDto;
import com.beluga.api.exception.factory.ErrorResponseDtoFactory;
import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.execution.service.ExecutionApiService;
import com.beluga.logging.CloseableContext;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import com.beluga.model.job_definition.exception.JobExecutionNotFoundException;
import com.beluga.service.exception.JobAlreadyRunningException;
import com.beluga.service.exception.JobDefinitionNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Map;

import static com.beluga.logging.ContextKeys.*;
import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/jobs/{jobDefinitionId}")
public class ExecutionController {

    private final ContextLogger logger;
    private final ExecutionApiService executionApiService;
    private final ErrorResponseDtoFactory errorResponseDtoFactory;

    public ExecutionController(final ContextLogger logger,
                               final ExecutionApiService executionApiService,
                               final ErrorResponseDtoFactory errorResponseDtoFactory) {
        this.logger = logger;
        this.executionApiService = executionApiService;
        this.errorResponseDtoFactory = errorResponseDtoFactory;
    }

    /**
     * Starts a new execution of a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @return the new execution, with its location.
     */
    @PostMapping("/executions")
    public ResponseEntity<ReadJobExecutionDto> start(@PathVariable("jobDefinitionId") final Long jobDefinitionId) {
        try (final CloseableContext ignored = logger.withKey(JOB_ID, jobDefinitionId.toString())) {
            logger.info("Starting job execution.");

            final ReadJobExecutionDto readJobExecutionDto = executionApiService.start(jobDefinitionId);
            final URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                    .path("/{id}")
                    .buildAndExpand(readJobExecutionDto.getId())
                    .toUri();

            return ResponseEntity.created(location)
                    .body(readJobExecutionDto);
        }
    }

    @ExceptionHandler(JobDefinitionNotFoundException.class)
    public ResponseEntity<Void> handle() {
        return ResponseEntity.notFound()
                .build();
    }

    @ExceptionHandler(JobExecutionNotFoundException.class)
    public ResponseEntity<Void> handleJobExecutionNotFound() {
        return ResponseEntity.notFound()
                .build();
    }

    @ExceptionHandler(InvalidJobStatusTransitionException.class)
    public ResponseEntity<ErrorResponseDto> handle(final InvalidJobStatusTransitionException invalidJobStatusTransitionException) {
        return ResponseEntity.status(CONFLICT)
                .body(errorResponseDtoFactory.create(invalidJobStatusTransitionException, CONFLICT));
    }

    @ExceptionHandler(JobAlreadyRunningException.class)
    public ResponseEntity<ErrorResponseDto> handle(final JobAlreadyRunningException jobAlreadyRunningException) {
        return ResponseEntity.status(CONFLICT)
                .body(errorResponseDtoFactory.create(jobAlreadyRunningException, CONFLICT));
    }

    /**
     * Stops an execution of a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @param executionId     the id of the {@link JobExecution}
     * @return {@link ResponseEntity#noContent()}
     */
    @PostMapping("/executions/{executionId}/stop")
    public ResponseEntity<Void> stop(@PathVariable("jobDefinitionId") final Long jobDefinitionId,
                                     @PathVariable("executionId") final Long executionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, executionId.toString()
        ))) {
            logger.info("Stopping job execution.");
            executionApiService.stop(jobDefinitionId, executionId);

            return ResponseEntity.noContent()
                    .build();
        }
    }

    /**
     * Pauses an execution of a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @param executionId     the id of the {@link JobExecution}
     * @return {@link ResponseEntity#noContent()}
     */
    @PostMapping("/executions/{executionId}/pause")
    public ResponseEntity<Void> pause(@PathVariable("jobDefinitionId") final Long jobDefinitionId,
                                      @PathVariable("executionId") final Long executionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, executionId.toString()
        ))) {
            logger.info("Pausing job execution.");
            executionApiService.pause(jobDefinitionId, executionId);

            return ResponseEntity.noContent()
                    .build();
        }
    }

    /**
     * Resumes a paused execution of a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @param executionId     the id of the {@link JobExecution}
     * @return {@link ResponseEntity#noContent()}
     */
    @PostMapping("/executions/{executionId}/resume")
    public ResponseEntity<Void> resume(@PathVariable("jobDefinitionId") final Long jobDefinitionId,
                                       @PathVariable("executionId") final Long executionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, executionId.toString()
        ))) {
            logger.info("Resuming job execution.");
            executionApiService.resume(jobDefinitionId, executionId);

            return ResponseEntity.noContent()
                    .build();
        }
    }

    /**
     * Retrieves the latest execution of a specific {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @return the latest execution.
     */
    @GetMapping("/executions/latest")
    public ResponseEntity<ReadJobExecutionDto> getLatestExecution(@PathVariable("jobDefinitionId") final Long jobDefinitionId) {
        try (final CloseableContext ignored = logger.withKey(JOB_ID, jobDefinitionId.toString())) {
            logger.info("Retrieving latest job execution.");
            return ResponseEntity.of(executionApiService.getLatestJobExecution(jobDefinitionId));
        }
    }

    /**
     * Retrieves all executions of a {@link JobDefinition}
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @return a list containing all executions of the job
     */
    @GetMapping("/executions")
    public List<ReadJobExecutionDto> getExecutions(@PathVariable("jobDefinitionId") final Long jobDefinitionId) {
        try (final CloseableContext ignored = logger.withKey(JOB_ID, jobDefinitionId.toString())) {
            logger.info("Retrieving all job executions.");
            return executionApiService.getExecutions(jobDefinitionId);
        }
    }

    /**
     * Retrieves an execution of a {@link JobDefinition}.
     *
     * @param jobDefinitionId the id of the {@link JobDefinition}
     * @param executionId     the id of the {@link JobExecution}
     * @return {@link ResponseEntity#noContent()}
     */
    @GetMapping("/executions/{executionId}")
    public ReadJobExecutionDto getExecution(@PathVariable("jobDefinitionId") final Long jobDefinitionId,
                                               @PathVariable("executionId") final Long executionId) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, executionId.toString()
        ))) {
            logger.info("Retrieving job execution.");
            return executionApiService.getExecution(jobDefinitionId, executionId);
        }
    }

    @GetMapping("/executions/{executionId}/tasks")
    public Page<ReadTaskExecutionDto> getTaskExecutions(@PathVariable("jobDefinitionId") final Long jobDefinitionId,
                                                        @PathVariable("executionId") final Long executionId,
                                                        @RequestParam("page") final int page,
                                                        @RequestParam("size") final int pageSize) {
        try (final CloseableContext ignored = logger.withKeys(Map.of(
                JOB_ID, jobDefinitionId.toString(),
                JOB_EXECUTION_ID, executionId.toString(),
                PAGE, String.valueOf(page),
                PAGE_SIZE, String.valueOf(pageSize)
        ))) {
            logger.info("Retrieving task executions for job.");
            return executionApiService.getTaskExecutions(jobDefinitionId, executionId, page, pageSize);
        }
    }
}

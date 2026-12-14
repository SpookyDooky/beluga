package com.beluga.api.results.service;

import com.beluga.api.execution.exception.TaskResultNotFoundException;
import com.beluga.api.results.dto.ResultFileInfoDto;
import com.beluga.api.results.dto.TaskResultDto;
import com.beluga.api.results.mapper.ResultFileInfoMapper;
import com.beluga.api.results.mapper.TaskResultDtoMapper;
import com.beluga.execution.model.task.Task;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.result.ResultFile;
import com.beluga.result_storage.ResultStorageService;
import com.beluga.service.job.JobDefinitionService;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.results.ResultFileService;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ResultService {

	private static final String DATA_FILE_NAME = "data.json";

	private final JobDefinitionService jobDefinitionService;
	private final JobExecutionService jobExecutionService;
	private final TaskExecutionService taskExecutionService;
	private final TaskResultDtoMapper taskResultDtoMapper;
	private final ResultFileInfoMapper resultFileInfoMapper;
	private final ResultStorageService resultStorageService;
	private final ResultFileService resultFileService;

	public ResultService(final JobDefinitionService jobDefinitionService,
	                     final JobExecutionService jobExecutionService,
	                     final TaskExecutionService taskExecutionService,
	                     final TaskResultDtoMapper taskResultDtoMapper,
	                     final ResultFileInfoMapper resultFileInfoMapper,
	                     final ResultStorageService resultStorageService,
						 final ResultFileService resultFileService) {
		this.jobDefinitionService = jobDefinitionService;
		this.jobExecutionService = jobExecutionService;
		this.taskExecutionService = taskExecutionService;
		this.taskResultDtoMapper = taskResultDtoMapper;
		this.resultFileInfoMapper = resultFileInfoMapper;
		this.resultStorageService = resultStorageService;
		this.resultFileService = resultFileService;
	}
	
	/**
	 * Retrieves the {@link Task} result for a single task.
	 *
	 * @param jobDefinitionId id of the {@link JobDefinition} a {@link Task} belongs to.
	 * @param executionId     id of the {@link JobExecution} a {@link Task} belongs to.
	 * @param taskExecutionId id of the {@link Task}.
	 * @return the task result.
	 */
	@Transactional
	public TaskResultDto getTaskResult(final Long jobDefinitionId,
	                                   final Long executionId,
	                                   final Long taskExecutionId) {
		validateTaskResultExists(jobDefinitionId, executionId, taskExecutionId);
		
		final TaskExecution taskExecution = taskExecutionService.getById(taskExecutionId);
		final ResultFile resultFile = resultFileService.findByTaskExecutionAndKey(taskExecution, DATA_FILE_NAME)
				.orElseThrow(TaskResultNotFoundException::new);

		return taskResultDtoMapper.map(resultFile);
	}


	/**
	 * Validates that the ids are actually related to each other.
	 * @throws TaskResultNotFoundException in case validation fails.
	 */
	private void validateTaskResultExists(final Long jobDefinitionId,
	                                      final Long executionId,
	                                      final Long taskExecutionId) {
		final Optional<JobDefinition> jobDefinitionOptional = jobDefinitionService.findById(jobDefinitionId);
		
		if (jobDefinitionOptional.isEmpty()) {
			throw new TaskResultNotFoundException();
		}
		
		if (jobExecutionService.findByIdAndJobDefinitionId(executionId, jobDefinitionId).isEmpty()) {
			throw new TaskResultNotFoundException();
		}
		
		final Optional<TaskExecution> taskExecutionOptional = taskExecutionService.findById(taskExecutionId);
		if (taskExecutionOptional.isEmpty()) {
			throw new TaskResultNotFoundException();
		}
		
		final TaskExecution taskExecution = taskExecutionOptional.get();
		if (!taskExecution.getJobExecution().getId().equals(executionId)) {
			throw new TaskResultNotFoundException();
		}
	}
	
	@Transactional
	public Page<TaskResultDto> getResults(final Long jobDefinitionId,
	                                      final Long jobExecutionId,
	                                      final int page,
	                                      final int pageSize) {
		final JobExecution jobExecution = jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId);

		return resultFileService.findByJobExecutionAndKeyPaged(
				jobExecution,
				DATA_FILE_NAME,
				createPageRequest(page, pageSize)
		).map(taskResultDtoMapper::map);
	}
	
	private PageRequest createPageRequest(final int page,
	                                      final int pageSize) {
		return PageRequest.of(page, pageSize);
	}
	
	@Transactional
	public List<ResultFileInfoDto> getResultFileInfo(final Long jobDefinitionId,
	                                                 final Long executionId,
	                                                 final Long taskExecutionId) {
		validateTaskResultExists(jobDefinitionId, executionId, taskExecutionId);
		final TaskExecution taskExecution = taskExecutionService.getById(taskExecutionId);
		
		return taskExecution.getResultFiles().stream()
				.map(resultFileInfoMapper::map)
				.toList();
	}
	
	@Transactional
	public byte[] getResultFileContent(final Long jobDefinitionId,
	                                   final Long executionId,
	                                   final Long taskExecutionId,
	                                   final String fileName) {
		validateTaskResultExists(jobDefinitionId, executionId, taskExecutionId);
		final ResultFile resultFile = taskExecutionService.getById(taskExecutionId)
				.getResultFileByKey(fileName);
		
		return resultStorageService.retrieve(resultFile.getResourceIdentifier());
	}
}

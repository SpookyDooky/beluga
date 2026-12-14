package com.beluga.api.results.service;

import com.beluga.api.execution.exception.TaskResultNotFoundException;
import com.beluga.api.results.dto.ResultFileInfoDto;
import com.beluga.api.results.dto.TaskResultDto;
import com.beluga.api.results.mapper.ResultFileInfoMapper;
import com.beluga.api.results.mapper.TaskResultDtoMapper;
import com.beluga.execution.model.task.TaskExecution;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.result.ResultFile;
import com.beluga.result_storage.ResultStorageService;
import com.beluga.service.job.JobDefinitionService;
import com.beluga.service.job.JobExecutionService;
import com.beluga.service.results.ResultFileService;
import com.beluga.service.task.TaskExecutionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResultServiceTest {

	private static final String DATA_FILE_NAME = "data.json";

	@Mock
	private JobDefinitionService jobDefinitionService;
	@Mock
	private JobExecutionService jobExecutionService;
	@Mock
	private TaskExecutionService taskExecutionService;
	@Mock
	private TaskResultDtoMapper taskResultDtoMapper;
	@Mock
	private ResultFileInfoMapper resultFileInfoMapper;
	@Mock
	private ResultStorageService resultStorageService;
	@Mock
	private ResultFileService resultFileService;

	@InjectMocks
	private ResultService resultService;
	
	@Captor
	private ArgumentCaptor<Pageable> pageableArgumentCaptor;
	
	@Test
	void shouldGetTaskResult() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final Long taskExecutionId = 3L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.of(mock()));

		final TaskExecution taskExecution = mock(RETURNS_DEEP_STUBS);
		when(taskExecutionService.findById(taskExecutionId)).thenReturn(Optional.of(taskExecution));
		when(taskExecutionService.getById(taskExecutionId)).thenReturn(taskExecution);
		when(taskExecution.getJobExecution().getId()).thenReturn(jobExecutionId);

		final ResultFile resultFile = mock();
		when(resultFileService.findByTaskExecutionAndKey(taskExecution, DATA_FILE_NAME)).thenReturn(Optional.of(resultFile));

		final TaskResultDto taskResultDto = mock();
		when(taskResultDtoMapper.map(resultFile)).thenReturn(taskResultDto);

		final TaskResultDto result = resultService.getTaskResult(
				jobDefinitionId, jobExecutionId, taskExecutionId
		);

		assertSame(taskResultDto, result);
	}
	
	/**
	 * Should throw an exception when the job definition is not found.
	 */
	@Test
	void shouldGetTaskResultNotFoundExceptionForGetTaskResult1() {
		final Long jobDefinitionId = 1L;
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.empty());
		
		assertThrowsTaskResultNotFoundExceptionForGetTaskResult(
				jobDefinitionId,
				2L,
				3L
		);
	}
	
	void assertThrowsTaskResultNotFoundExceptionForGetTaskResult(final Long jobDefinitionId,
	                                                             final Long jobExecutionId,
	                                                             final Long taskExecutionId) {
		assertThrows(TaskResultNotFoundException.class, () -> {
			resultService.getTaskResult(
					jobDefinitionId,
					jobExecutionId,
					taskExecutionId
			);
		});
	}
	
	/**
	 * Should throw an exception when the job execution does not belong to the job definition.
	 */
	@Test
	void shouldGetTaskResultNotFoundExceptionForGetTaskResult2() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.empty());
		
		assertThrowsTaskResultNotFoundExceptionForGetTaskResult(
				jobDefinitionId,
				jobExecutionId,
				3L
		);
	}
	
	/**
	 * Should throw an exception when the task execution does not exist.
	 */
	@Test
	void shouldGetTaskResultNotFoundExceptionForGetTaskResult3() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final Long taskExecutionId = 3L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.of(mock()));
		
		when(taskExecutionService.findById(taskExecutionId)).thenReturn(Optional.empty());
		
		assertThrowsTaskResultNotFoundExceptionForGetTaskResult(
				jobDefinitionId,
				jobExecutionId,
				taskExecutionId
		);
	}
	
	/**
	 * Should throw an exception when task execution does not belong to job execution.
	 */
	@Test
	void shouldGetTaskResultNotFoundExceptionForGetTaskResult4() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final Long taskExecutionId = 3L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.of(mock()));
		
		final TaskExecution taskExecution = mock(RETURNS_DEEP_STUBS);
		when(taskExecutionService.findById(taskExecutionId)).thenReturn(Optional.of(taskExecution));
		when(taskExecution.getJobExecution().getId()).thenReturn(4L);
		
		assertThrowsTaskResultNotFoundExceptionForGetTaskResult(
				jobDefinitionId,
				jobExecutionId,
				taskExecutionId
		);
	}
	
	@Test
	void shouldGetResults() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 1L;
		final int page = 0;
		final int pageSize = 1;
		
		final JobExecution jobExecution = mock();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(jobExecution);

		final ResultFile resultFile = mock();
		final Page<ResultFile> resultFilePage = new PageImpl<>(List.of(resultFile));
		when(resultFileService.findByJobExecutionAndKeyPaged(
				eq(jobExecution),
				eq(DATA_FILE_NAME),
				pageableArgumentCaptor.capture()
		)).thenReturn(resultFilePage);

		final TaskResultDto taskResultDto = mock();
		when(taskResultDtoMapper.map(resultFile)).thenReturn(taskResultDto);

		final Page<TaskResultDto> result = resultService.getResults(
				jobDefinitionId,
				jobExecutionId,
				page,
				pageSize
		);

		assertEquals(1, result.getTotalElements());
		assertTrue(result.get().toList().contains(taskResultDto));
	}
	
	@Test
	void shouldGetResultFileInfo() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final Long taskExecutionId = 3L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.of(mock()));
		
		final TaskExecution taskExecution = mock(RETURNS_DEEP_STUBS);
		when(taskExecutionService.findById(taskExecutionId)).thenReturn(Optional.of(taskExecution));
		when(taskExecutionService.getById(taskExecutionId)).thenReturn(taskExecution);
		when(taskExecution.getJobExecution().getId()).thenReturn(jobExecutionId);
		
		final ResultFile resultFile = mock();
		when(taskExecution.getResultFiles()).thenReturn(List.of(resultFile));
		
		final ResultFileInfoDto resultFileInfoDto = mock();
		when(resultFileInfoMapper.map(resultFile)).thenReturn(resultFileInfoDto);
		
		final List<ResultFileInfoDto> result = resultService.getResultFileInfo(
				jobDefinitionId,
				jobExecutionId,
				taskExecutionId
		);
		
		assertEquals(1, result.size());
		assertTrue(result.contains(resultFileInfoDto));
	}
	
	@Test
	void shouldGetResultFileContent() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final Long taskExecutionId = 3L;
		
		final JobDefinition jobDefinition = mock();
		when(jobDefinitionService.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(jobExecutionService.findByIdAndJobDefinitionId(jobExecutionId, jobDefinitionId)).thenReturn(Optional.of(mock()));
		
		final TaskExecution taskExecution = mock(RETURNS_DEEP_STUBS);
		when(taskExecutionService.findById(taskExecutionId)).thenReturn(Optional.of(taskExecution));
		when(taskExecutionService.getById(taskExecutionId)).thenReturn(taskExecution);
		when(taskExecution.getJobExecution().getId()).thenReturn(jobExecutionId);
		
		final String fileKey = "fileKey";
		final ResultFile resultFile = mock();
		when(taskExecution.getResultFileByKey(fileKey)).thenReturn(resultFile);
		when(resultFile.getResourceIdentifier()).thenReturn("resourceIdentifier");
		
		final byte[] content = new byte[1];
		when(resultStorageService.retrieve(resultFile.getResourceIdentifier())).thenReturn(content);
		
		final byte[] result = resultService.getResultFileContent(
				jobDefinitionId,
				jobExecutionId,
				taskExecutionId,
				fileKey
		);
		
		assertSame(content, result);
	}
}
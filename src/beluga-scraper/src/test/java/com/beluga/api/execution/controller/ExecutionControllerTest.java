package com.beluga.api.execution.controller;

import com.beluga.api.exception.dto.ErrorResponseDto;
import com.beluga.api.exception.factory.ErrorResponseDtoFactory;
import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskExecutionDto;
import com.beluga.api.execution.service.ExecutionApiService;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import com.beluga.service.exception.JobAlreadyRunningException;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.CONFLICT;

@ExtendWith(MockitoExtension.class)
class ExecutionControllerTest {

	@Mock
	private ContextLogger logger;
	@Mock
	private ExecutionApiService executionApiService;
	@Mock
	private ErrorResponseDtoFactory errorResponseDtoFactory;
	
	@InjectMocks
	private ExecutionController executionController;
	
	@Test
	void shouldStart() {
		final Long jobId = 123L;
		final ReadJobExecutionDto expected = Instancio.create(ReadJobExecutionDto.class);
		when(executionApiService.start(jobId)).thenReturn(expected);
		
		final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/jobs/" + jobId + "/executions");
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

		try {
			final ResponseEntity<ReadJobExecutionDto> response = executionController.start(jobId);
			
			assertEquals(201, response.getStatusCode().value());
			assertEquals("http://localhost/jobs/" + jobId + "/executions/" + expected.getId(), response.getHeaders().getLocation().toString());
			assertSame(expected, response.getBody());
		} finally {
			RequestContextHolder.resetRequestAttributes();
		}
	}
	
	@Test
	void shouldStop() {
		final Long jobId = 123L;
		final Long executionId = 321L;
		
		final ResponseEntity<Void> response = executionController.stop(jobId, executionId);
		
		assertEquals(204, response.getStatusCode().value());
		verify(executionApiService).stop(jobId, executionId);
	}
	
	@Test
	void shouldPause() {
		final Long jobId = 123L;
		final Long executionId = 321L;
		
		final ResponseEntity<Void> response = executionController.pause(jobId, executionId);
		
		assertEquals(204, response.getStatusCode().value());
		verify(executionApiService).pause(jobId, executionId);
	}
	
	@Test
	void shouldResume() {
		final Long jobId = 123L;
		final Long executionId = 321L;
		
		final ResponseEntity<Void> response = executionController.resume(jobId, executionId);
		
		assertEquals(204, response.getStatusCode().value());
		verify(executionApiService).resume(jobId, executionId);
	}
	
	@Test
	void shouldGetNotFoundForJobDefinitionNotFound() {
		final ResponseEntity<Void> response = executionController.handle();
		
		assertEquals(404, response.getStatusCode().value());
	}
	
	@Test
	void shouldGetNotFoundForJobExecutionNotFound() {
		final ResponseEntity<Void> response = executionController.handleJobExecutionNotFound();
		
		assertEquals(404, response.getStatusCode().value());
	}
	
	@Test
	void shouldGetConflictForInvalidJobStatusTransition() {
		final InvalidJobStatusTransitionException exception = mock();
		final ErrorResponseDto expected = mock();
		when(errorResponseDtoFactory.create(exception, CONFLICT)).thenReturn(expected);
		
		final ResponseEntity<ErrorResponseDto> response = executionController.handle(exception);
		
		assertEquals(409, response.getStatusCode().value());
		assertSame(expected, response.getBody());
	}
	
	@Test
	void shouldGetConflictForJobAlreadyRunning() {
		final JobAlreadyRunningException exception = mock();
		final ErrorResponseDto expected = mock();
		when(errorResponseDtoFactory.create(exception, CONFLICT)).thenReturn(expected);
		
		final ResponseEntity<ErrorResponseDto> response = executionController.handle(exception);
		
		assertEquals(409, response.getStatusCode().value());
		assertSame(expected, response.getBody());
	}
	
	@Test
	void shouldGetLatestExecution() {
		final Long jobDefinitionId = 123L;
		final ReadJobExecutionDto expected = mock();
		when(executionApiService.getLatestJobExecution(jobDefinitionId)).thenReturn(Optional.of(expected));
		
		final ResponseEntity<ReadJobExecutionDto> result = executionController.getLatestExecution(jobDefinitionId);
		
		assertSame(expected, result.getBody());
	}
	
	@Test
	void shouldGetNotFoundWhenGettingLatestExecution() {
		final Long jobDefinitionId = 321L;
		when(executionApiService.getLatestJobExecution(jobDefinitionId)).thenReturn(Optional.empty());
		
		final ResponseEntity<ReadJobExecutionDto> result = executionController.getLatestExecution(jobDefinitionId);
	
		assertEquals(404, result.getStatusCode().value());
	}
	
	@Test
	void shouldGetExecutions() {
		final Long jobDefinitionId = 543L;
		final List<ReadJobExecutionDto> expected = List.of();
		when(executionApiService.getExecutions(jobDefinitionId)).thenReturn(expected);
		
		final List<ReadJobExecutionDto> result = executionController.getExecutions(jobDefinitionId);
		
		assertSame(expected, result);
	}
	
	@Test
	void shouldGetExecution() {
		final Long jobDefinitionId = 123L;
		final Long jobExecutionId = 123L;
		
		final ReadJobExecutionDto expected = mock();
		when(executionApiService.getExecution(jobDefinitionId, jobExecutionId)).thenReturn(expected);
		
		final ReadJobExecutionDto result = executionController.getExecution(jobDefinitionId, jobExecutionId);

		assertSame(expected, result);
	}

	@Test
	void shouldGetTaskExecutions() {
		final Long jobDefinitionId = 1L;
		final Long jobExecutionId = 2L;
		final int page = 0;
		final int pageSize = 1;

		final Page<ReadTaskExecutionDto> expected = mock();
		when(executionApiService.getTaskExecutions(jobDefinitionId, jobExecutionId, page, pageSize)).thenReturn(expected);

		final Page<ReadTaskExecutionDto> result = executionController.getTaskExecutions(jobDefinitionId, jobExecutionId, page, pageSize);

		assertSame(expected, result);
	}
}
package com.beluga.api.execution.mapper;

import com.beluga.api.execution.dto.ReadJobExecutionDto;
import com.beluga.api.execution.dto.ReadTaskCountsDto;
import com.beluga.model.job_definition.JobExecution;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadJobExecutionMapperTest {

	@Mock
	private ReadTaskCountsDtoMapper readTaskCountsDtoMapper;

	@InjectMocks
	private ReadJobExecutionMapperImpl mapper;
	
	@Test
	void shouldMap() {
		final JobExecution jobExecution = Instancio.create(JobExecution.class);

		final ReadTaskCountsDto readTaskCountsDto = mock();
		when(readTaskCountsDtoMapper.map(jobExecution.getId())).thenReturn(readTaskCountsDto);

		final ReadJobExecutionDto readJobExecutionDto = mapper.map(jobExecution);
		
		assertEquals(jobExecution.getId(), readJobExecutionDto.getId());
		assertEquals(jobExecution.getExecutedAt(), readJobExecutionDto.getExecutedAt());
		assertEquals(jobExecution.getStatus(), readJobExecutionDto.getStatus());
		assertSame(readTaskCountsDto, readJobExecutionDto.getTaskCounts());
	}
}
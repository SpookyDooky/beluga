package com.beluga.api.execution.mapper;

import com.beluga.api.execution.dto.ReadTaskCountsDto;
import com.beluga.service.task.TaskExecutionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.beluga.execution.model.task.TaskStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReadTaskCountsDtoMapperTest {

	@Mock
	private TaskExecutionService taskExecutionService;

	@InjectMocks
	private ReadTaskCountsDtoMapper mapper;

	@Test
	void shouldMap() {
		final Long jobExecutionId = 123L;
        
		when(taskExecutionService.countByStatusAndJobExecutionId(PLANNED, jobExecutionId)).thenReturn(1);
		when(taskExecutionService.countByStatusAndJobExecutionId(ACTIVE, jobExecutionId)).thenReturn(2);
		when(taskExecutionService.countByStatusAndJobExecutionId(COMPLETED, jobExecutionId)).thenReturn(3);
		when(taskExecutionService.countByStatusAndJobExecutionId(FAILED, jobExecutionId)).thenReturn(4);
		when(taskExecutionService.countByStatusAndJobExecutionId(PAUSED, jobExecutionId)).thenReturn(5);
		when(taskExecutionService.countByStatusAndJobExecutionId(STOPPED, jobExecutionId)).thenReturn(6);

		final ReadTaskCountsDto readTaskCountsDto = mapper.map(jobExecutionId);

		assertEquals(1, readTaskCountsDto.getPlanned());
		assertEquals(2, readTaskCountsDto.getActive());
		assertEquals(3, readTaskCountsDto.getCompleted());
		assertEquals(4, readTaskCountsDto.getFailed());
		assertEquals(5, readTaskCountsDto.getPaused());
		assertEquals(6, readTaskCountsDto.getStopped());
	}
}

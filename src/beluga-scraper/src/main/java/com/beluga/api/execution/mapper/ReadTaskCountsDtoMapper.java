package com.beluga.api.execution.mapper;

import com.beluga.api.execution.dto.ReadTaskCountsDto;
import com.beluga.service.task.TaskExecutionService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static com.beluga.execution.model.task.TaskStatus.*;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Component
public class ReadTaskCountsDtoMapper {

    private final TaskExecutionService taskExecutionService;

    public ReadTaskCountsDtoMapper(final TaskExecutionService taskExecutionService) {
        this.taskExecutionService = taskExecutionService;
    }

    @Transactional(propagation = MANDATORY)
    public ReadTaskCountsDto map(final Long jobExecutionId) {
        final ReadTaskCountsDto taskCounts = new ReadTaskCountsDto();

        taskCounts.setPlanned(taskExecutionService.countByStatusAndJobExecutionId(PLANNED, jobExecutionId));
        taskCounts.setActive(taskExecutionService.countByStatusAndJobExecutionId(ACTIVE, jobExecutionId));
        taskCounts.setCompleted(taskExecutionService.countByStatusAndJobExecutionId(COMPLETED, jobExecutionId));
        taskCounts.setFailed(taskExecutionService.countByStatusAndJobExecutionId(FAILED, jobExecutionId));
        taskCounts.setPaused(taskExecutionService.countByStatusAndJobExecutionId(PAUSED, jobExecutionId));
        taskCounts.setStopped(taskExecutionService.countByStatusAndJobExecutionId(STOPPED, jobExecutionId));

        return taskCounts;
    }
}

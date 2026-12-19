package com.beluga.activity_logging.service;

import com.beluga.activity_logging.activitiy.Activity;
import com.beluga.activity_logging.event.ActivityEvent;
import com.beluga.activity_logging.model.ActivityLog;
import com.beluga.activity_logging.repository.ActivityLogRepository;
import com.beluga.logging.ContextLogger;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * This service takes care of collecting all the {@link ActivityEvent}'s. It temporarily stores the {@link ActivityLog}'s
 * in memory before flushing them after x amount of time.
 */
@Service
public class ActivityLoggingService {
	
	private final ContextLogger logger;
	private final ActivityLogMapper activityLogMapper;
	private final ActivityLogRepository repository;
	
	public ActivityLoggingService(final ContextLogger logger,
	                              final ActivityLogMapper activityLogMapper,
	                              final ActivityLogRepository repository) {
		this.logger = logger;
		this.activityLogMapper = activityLogMapper;
		this.repository = repository;
	}

	/**
	 * Stores an {@link Activity} from the {@link ActivityEvent}.
	 * @param event the {@link ActivityEvent} containing the activity to save.
	 */
	@Async
	@EventListener
	@Transactional
	public void onActivityEvent(final ActivityEvent event) {
		logger.debug("Received new activity.");
		final ActivityLog activityLog = activityLogMapper.map(event.getActivity());
		
		repository.save(activityLog);
	}
}

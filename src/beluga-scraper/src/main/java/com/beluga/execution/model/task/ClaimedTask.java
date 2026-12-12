package com.beluga.execution.model.task;

import java.net.URL;

/**
 * A {@link TaskExecution} claimed for execution: only what the executor needs, so claiming loads no entities.
 *
 * @param id  the id of the {@link TaskExecution}.
 * @param url the url of its {@link TaskDefinition}.
 */
public record ClaimedTask(Long id, URL url) {
}

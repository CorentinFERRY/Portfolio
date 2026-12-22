package io.github.corentinferry.controller;

import java.util.HashSet;
import java.util.List;

/**
 * The new order of a bubble group, as the admin dashboard sends it: the ids of
 * all its bubbles. A list that no group could match (absent, or with an id
 * that is null, not positive or given twice) is refused here, before the
 * controller runs, so that it is answered like any other unusable body.
 */
@StrictJsonBody
public record AdminBubbleOrderRequest(List<Long> ids) {

	public AdminBubbleOrderRequest {
		if (ids == null || ids.stream().anyMatch(id -> id == null || id <= 0)
				|| new HashSet<>(ids).size() != ids.size()) {
			throw new InvalidHomeRequestException();
		}
		ids = List.copyOf(ids);
	}
}

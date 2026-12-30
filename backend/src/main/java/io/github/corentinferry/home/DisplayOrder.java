package io.github.corentinferry.home;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The positions of the elements that are shown together. The elements given
 * here are all of them, in their display order. Their stored positions may have
 * gaps, or repeat; only a removal or a new order makes them 0 to n-1 again.
 */
final class DisplayOrder {

	private DisplayOrder() {
	}

	/** After the last position, not at the number of elements, since there may be gaps. */
	static int afterLast(List<? extends OrderedElement> present) {
		return present.isEmpty() ? 0 : present.getLast().position() + 1;
	}

	/** Gives the elements other than the removed one the positions 0 to n-1, in the same order. */
	static void closeRanksWithout(List<? extends OrderedElement> present, Long removedId) {
		renumber(present.stream().filter(element -> !element.id().equals(removedId)).toList());
	}

	/**
	 * Gives the elements the positions 0 to n-1, in the order of the ids, which
	 * the caller has checked to be distinct. Ids that are not exactly those of
	 * the elements are refused before any of them moves.
	 */
	static void apply(List<? extends OrderedElement> present, List<Long> ids) {
		Map<Long, OrderedElement> byId = new HashMap<>();
		for (OrderedElement element : present) {
			byId.put(element.id(), element);
		}
		if (!Set.copyOf(ids).equals(byId.keySet())) {
			throw new StaleOrderException();
		}
		renumber(ids.stream().map(byId::get).toList());
	}

	private static void renumber(List<? extends OrderedElement> ordered) {
		for (int position = 0; position < ordered.size(); position++) {
			ordered.get(position).moveTo(position);
		}
	}

}

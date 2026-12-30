package io.github.corentinferry.controller;

import io.github.corentinferry.home.BubbleGroup;

/**
 * A new bubble, as the admin dashboard sends it. No position: the server puts
 * the bubble at the end of its group. A component left out or {@code null} is
 * refused by the content rules, which also normalise the label.
 */
@StrictJsonBody
public record AdminBubbleRequest(BubbleGroup group, String label) {
}

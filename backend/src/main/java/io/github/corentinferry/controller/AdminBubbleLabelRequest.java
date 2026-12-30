package io.github.corentinferry.controller;

/**
 * The new label of a bubble, as the admin dashboard sends it. A label left out
 * or {@code null} is refused by the content rules, which also normalise it.
 */
@StrictJsonBody
public record AdminBubbleLabelRequest(String label) {
}

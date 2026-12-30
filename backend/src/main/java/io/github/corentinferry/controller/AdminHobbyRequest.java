package io.github.corentinferry.controller;

/**
 * A main hobby, as the admin dashboard sends it. No position: the server
 * decides it. A component left out or {@code null} is absent, and refused by
 * the content rules, since both texts are required. The rules also normalise
 * them.
 */
@StrictJsonBody
public record AdminHobbyRequest(String title, String description) {
}

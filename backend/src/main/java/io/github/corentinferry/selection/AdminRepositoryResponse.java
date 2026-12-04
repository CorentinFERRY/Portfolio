package io.github.corentinferry.selection;

/**
 * One repository as the admin dashboard needs it to choose what to publish:
 * enough to recognise it, and whether it is published. Never the entity nor
 * GithubRepository, so that a new upstream field cannot reach the client.
 */
public record AdminRepositoryResponse(
		long id,
		String name,
		String description,
		String language,
		String pushedAt,
		boolean selected
) {
}

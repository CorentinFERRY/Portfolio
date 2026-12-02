package io.github.corentinferry.selection;

import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The admin list without the web layer: the selection flag, the shared order
 * and the duplicates are decided here, not in the controller.
 */
class AdminRepositoryServiceTest {

	private final GithubApiClient githubApiClient = mock(GithubApiClient.class);
	private final RepositorySelectionService selectionService = mock(RepositorySelectionService.class);

	private AdminRepositoryService service() {
		return new AdminRepositoryService(githubApiClient, selectionService);
	}

	// R12
	@Test
	void marksOnlySelectedIds() {
		when(selectionService.list()).thenReturn(List.of(10L, 30L));
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(10L, "first", "2026-03-01T00:00:00Z"),
				githubRepo(20L, "second", "2026-02-01T00:00:00Z"),
				githubRepo(30L, "third", "2026-01-01T00:00:00Z")));

		assertEquals(List.of(
				response(10L, "first", "2026-03-01T00:00:00Z", true),
				response(20L, "second", "2026-02-01T00:00:00Z", false),
				response(30L, "third", "2026-01-01T00:00:00Z", true)), service().listRepositories());
	}

	// R15
	@Test
	void sortsNewestFirstWithNullLast() {
		when(selectionService.list()).thenReturn(List.of());
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(2L, "old", "2026-01-01T00:00:00Z"),
				githubRepo(4L, "never-pushed", null),
				githubRepo(1L, "new", "2026-12-01T00:00:00Z"),
				githubRepo(3L, "middle", "2026-10-01T00:00:00Z")));

		assertEquals(List.of(
				response(1L, "new", "2026-12-01T00:00:00Z", false),
				response(3L, "middle", "2026-10-01T00:00:00Z", false),
				response(2L, "old", "2026-01-01T00:00:00Z", false),
				response(4L, "never-pushed", null, false)), service().listRepositories());
	}

	// Q4: the first occurrence in GitHub order wins, as on /api/projects. It is
	// the older one on purpose, so that keeping the newest would fail.
	@Test
	void duplicateGithubIdsAreListedOnce() {
		when(selectionService.list()).thenReturn(List.of(1L));
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "first", "2026-01-01T00:00:00Z"),
				githubRepo(1L, "second", "2026-02-01T00:00:00Z")));

		assertEquals(List.of(response(1L, "first", "2026-01-01T00:00:00Z", true)), service().listRepositories());
	}

	private static GithubRepository githubRepo(long id, String name, String pushedAt) {
		return new GithubRepository(id, name, "description-" + id, "https://example.invalid/" + name,
				"https://home-" + id + ".example", "Java-" + id, List.of("ignored"), 5, false, false, pushedAt);
	}

	private static AdminRepositoryResponse response(long id, String name, String pushedAt, boolean selected) {
		return new AdminRepositoryResponse(id, name, "description-" + id, "Java-" + id, pushedAt, selected);
	}
}

package io.github.corentinferry.selection;

import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The admin list and the admin selection without the web layer: the selection
 * flag, the shared order, the duplicates and the absorbed race are decided
 * here, not in the controller.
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

	// R33: a unique violation means the row is already there, written by a
	// concurrent request; the selection holds, as the caller asked.
	@Test
	void primaryKeyViolationIsAbsorbed() {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(42L, "chosen", null)));
		doThrow(integrityViolation("23505")).when(selectionService).add(42L);

		assertDoesNotThrow(() -> service().select("42"));
		verify(selectionService).add(42L);
	}

	// R33: any other integrity violation is a real failure and propagates as is.
	@Test
	void otherIntegrityViolationPropagates() {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(42L, "chosen", null)));
		DataIntegrityViolationException notNull = integrityViolation("23502");
		doThrow(notNull).when(selectionService).add(42L);

		DataIntegrityViolationException thrown =
				assertThrowsExactly(DataIntegrityViolationException.class, () -> service().select("42"));
		assertSame(notNull, thrown);
	}

	// R39: a removal never needs GitHub, so a GitHub failure or a repository
	// deleted there cannot block it.
	@Test
	void deselectRemovesWithoutCallingGithub() {
		service().deselect("42");

		verify(selectionService).remove(42L);
		verifyNoInteractions(githubApiClient);
	}

	/** Spring's translation, with the driver's SQLState two levels down, as at a JPA commit. */
	private static DataIntegrityViolationException integrityViolation(String sqlState) {
		SQLException driver = new SQLException("constraint violated", sqlState);
		return new DataIntegrityViolationException("could not execute statement",
				new RuntimeException("statement failed", driver));
	}

	private static GithubRepository githubRepo(long id, String name, String pushedAt) {
		return new GithubRepository(id, name, "description-" + id, "https://example.invalid/" + name,
				"https://home-" + id + ".example", "Java-" + id, List.of("ignored"), 5, false, false, pushedAt);
	}

	private static AdminRepositoryResponse response(long id, String name, String pushedAt, boolean selected) {
		return new AdminRepositoryResponse(id, name, "description-" + id, "Java-" + id, pushedAt, selected);
	}
}

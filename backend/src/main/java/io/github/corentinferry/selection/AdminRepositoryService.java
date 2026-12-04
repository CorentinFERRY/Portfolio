package io.github.corentinferry.selection;

import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import io.github.corentinferry.project.PushedAtOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lists every repository GitHub returns, marked with its selection, and adds
 * one of them to the selection or removes one from it, for the admin
 * dashboard.
 */
@Service
public class AdminRepositoryService {

	private static final Pattern GITHUB_ID = Pattern.compile("[1-9][0-9]{0,18}");
	private static final String UNIQUE_VIOLATION = "23505";

	private final GithubApiClient githubApiClient;
	private final RepositorySelectionService selectionService;

	public AdminRepositoryService(GithubApiClient githubApiClient, RepositorySelectionService selectionService) {
		this.githubApiClient = githubApiClient;
		this.selectionService = selectionService;
	}

	/**
	 * GitHub is called even when nothing is selected: the admin chooses among
	 * all repositories. A selected id that GitHub no longer returns has nothing
	 * to show and is left out. A duplicate id keeps its first occurrence, as on
	 * the public list, and the order is the one of the public cards.
	 */
	public List<AdminRepositoryResponse> listRepositories() {
		Set<Long> selectedIds = new HashSet<>(selectionService.list());
		List<AdminRepositoryResponse> repositories = new ArrayList<>();
		Set<Long> seenIds = new HashSet<>();
		for (GithubRepository repository : githubApiClient.listPublicRepositories()) {
			if (!seenIds.add(repository.id())) {
				continue;
			}
			repositories.add(new AdminRepositoryResponse(repository.id(), repository.name(),
					repository.description(), repository.language(), repository.pushedAt(),
					selectedIds.contains(repository.id())));
		}
		return repositories.stream()
				.sorted(Comparator.comparing(AdminRepositoryResponse::pushedAt, PushedAtOrder.NEWEST_FIRST))
				.toList();
	}

	/**
	 * Adds a repository to the selection, in this order: the id is checked
	 * before GitHub is called, and GitHub before anything is written, so that
	 * a refused request neither spends the quota nor leaves a row.
	 *
	 * <p>Not transactional on purpose. The insert runs at the commit of
	 * {@link RepositorySelectionService#add}, so its primary key violation
	 * surfaces from that call; inside a wider transaction it would surface at
	 * the outer commit, after this catch.
	 */
	public void select(String rawId) {
		long githubId = parseId(rawId);
		boolean mine = githubApiClient.listPublicRepositories().stream()
				.anyMatch(repository -> repository.id() == githubId);
		if (!mine) {
			throw new RepositoryNotFoundException();
		}
		try {
			selectionService.add(githubId);
		} catch (DataIntegrityViolationException exception) {
			// A concurrent request inserted the same id after add() found it
			// absent: the selection holds, as asked. Any other violation is a
			// real failure.
			if (!isUniqueViolation(exception)) {
				throw exception;
			}
		}
	}

	/**
	 * Removes a repository from the selection. Idempotent: an id never
	 * selected is simply not there. GitHub is never called, so that a
	 * repository deleted there, or GitHub being down, cannot keep it on the
	 * public list. The id gets the same check as an addition.
	 */
	public void deselect(String rawId) {
		selectionService.remove(parseId(rawId));
	}

	/**
	 * Only ASCII digits without a sign or a leading zero: Long.parseLong alone
	 * would accept "+5", "007" and other scripts' digits. parseLong then
	 * rejects what overflows a long.
	 */
	private static long parseId(String rawId) {
		if (!GITHUB_ID.matcher(rawId).matches()) {
			throw new InvalidRepositoryIdException();
		}
		try {
			return Long.parseLong(rawId);
		} catch (NumberFormatException exception) {
			throw new InvalidRepositoryIdException();
		}
	}

	/**
	 * SQLState 23505 is the unique violation of the SQL standard, on H2 as on
	 * PostgreSQL; the primary key is the only unique constraint of the table.
	 */
	private static boolean isUniqueViolation(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException && UNIQUE_VIOLATION.equals(sqlException.getSQLState())) {
				return true;
			}
		}
		return false;
	}
}

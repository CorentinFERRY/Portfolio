package io.github.corentinferry.selection;

import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import io.github.corentinferry.project.PushedAtOrder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lists every repository GitHub returns, marked with its selection, for the
 * admin dashboard.
 */
@Service
public class AdminRepositoryService {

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
}

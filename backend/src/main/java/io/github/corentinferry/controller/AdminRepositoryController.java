package io.github.corentinferry.controller;

import io.github.corentinferry.selection.AdminRepositoryResponse;
import io.github.corentinferry.selection.AdminRepositoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin endpoint listing my repositories with their selection. It sits under
 * /api/admin, so the security chain requires the auth cookie before it runs.
 */
@RestController
public class AdminRepositoryController {

	private final AdminRepositoryService repositoryService;

	public AdminRepositoryController(AdminRepositoryService repositoryService) {
		this.repositoryService = repositoryService;
	}

	@GetMapping("/api/admin/repositories")
	public List<AdminRepositoryResponse> listRepositories() {
		return repositoryService.listRepositories();
	}
}

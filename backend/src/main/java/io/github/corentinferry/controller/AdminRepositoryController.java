package io.github.corentinferry.controller;

import io.github.corentinferry.selection.AdminRepositoryResponse;
import io.github.corentinferry.selection.AdminRepositoryService;
import io.github.corentinferry.selection.RepositoryNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin endpoints listing my repositories with their selection, adding one
 * to it and removing one from it. They sit under /api/admin, so the security
 * chain requires the auth cookie, and the CSRF token for the PUT and the
 * DELETE, before they run.
 */
@RestController
public class AdminRepositoryController {

	private static final ErrorBody REPOSITORY_NOT_FOUND = new ErrorBody("repository_not_found");

	private final AdminRepositoryService repositoryService;

	public AdminRepositoryController(AdminRepositoryService repositoryService) {
		this.repositoryService = repositoryService;
	}

	@GetMapping("/api/admin/repositories")
	public List<AdminRepositoryResponse> listRepositories() {
		return repositoryService.listRepositories();
	}

	/**
	 * Idempotent, without a body. The id stays a String here: the service
	 * checks its format, so that every malformed id gets the same generic 400.
	 */
	@PutMapping("/api/admin/repositories/{id}/selection")
	public ResponseEntity<Void> selectRepository(@PathVariable String id) {
		repositoryService.select(id);
		return ResponseEntity.noContent().build();
	}

	/**
	 * Idempotent, without a body: 204 whether the id was selected or not,
	 * since the caller's goal, an id out of the selection, holds either way.
	 * GitHub is not consulted. The id stays a String for the same 400 as the
	 * PUT.
	 */
	@DeleteMapping("/api/admin/repositories/{id}/selection")
	public ResponseEntity<Void> deselectRepository(@PathVariable String id) {
		repositoryService.deselect(id);
		return ResponseEntity.noContent().build();
	}

	/**
	 * Only this exact type: a local handler wins over the global advice, so a
	 * parent type here would take the GitHub failures from
	 * GithubFailureAdvice.
	 */
	@ExceptionHandler(RepositoryNotFoundException.class)
	ResponseEntity<ErrorBody> repositoryNotFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
				.body(REPOSITORY_NOT_FOUND);
	}

	/** A code, never a detail. */
	record ErrorBody(String error) {
	}
}

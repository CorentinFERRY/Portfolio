package io.github.corentinferry.controller;

import io.github.corentinferry.home.AdminHomeResponse;
import io.github.corentinferry.home.HomeContentWriteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The writes of the main hobbies by the admin. Under /api/admin, so the
 * security chain requires the auth cookie and the CSRF token before it runs,
 * and marked as a writer of the home content, so that a refusal is answered
 * without its value.
 */
@HomeContentWrites
@RestController
public class AdminHomeHobbyController {

	private final HomeContentWriteService homeContentWriteService;

	public AdminHomeHobbyController(HomeContentWriteService homeContentWriteService) {
		this.homeContentWriteService = homeContentWriteService;
	}

	/** Answers the stored hobby: its id, which the dashboard needs to change it, and its normalised texts. */
	@PostMapping(value = "/api/admin/home/hobbies", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public AdminHomeResponse.Hobby createHobby(@RequestBody AdminHobbyRequest request) {
		return homeContentWriteService.createHobby(request.title(), request.description());
	}

	@PutMapping("/api/admin/home/hobbies/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateHobby(@PathVariable String id, @RequestBody AdminHobbyRequest request) {
		homeContentWriteService.updateHobby(HomePathVariables.id(id), request.title(), request.description());
	}

	@DeleteMapping("/api/admin/home/hobbies/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteHobby(@PathVariable String id) {
		homeContentWriteService.deleteHobby(HomePathVariables.id(id));
	}

}

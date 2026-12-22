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
 * The writes of the home bubbles by the admin. Under /api/admin, so the
 * security chain requires the auth cookie and the CSRF token before it runs,
 * and marked as a writer of the home content, so that a refusal is answered
 * without its value.
 */
@HomeContentWrites
@RestController
public class AdminHomeBubbleController {

	private final HomeContentWriteService homeContentWriteService;

	public AdminHomeBubbleController(HomeContentWriteService homeContentWriteService) {
		this.homeContentWriteService = homeContentWriteService;
	}

	/** Answers the stored bubble: its id, which the dashboard needs to change it, and its normalised label. */
	@PostMapping(value = "/api/admin/home/bubbles", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public AdminHomeResponse.Bubble createBubble(@RequestBody AdminBubbleRequest request) {
		return homeContentWriteService.createBubble(request.group(), request.label());
	}

	@PutMapping("/api/admin/home/bubbles/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void renameBubble(@PathVariable String id, @RequestBody AdminBubbleLabelRequest request) {
		homeContentWriteService.renameBubble(HomePathVariables.id(id), request.label());
	}

	@DeleteMapping("/api/admin/home/bubbles/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteBubble(@PathVariable String id) {
		homeContentWriteService.deleteBubble(HomePathVariables.id(id));
	}

	@PutMapping("/api/admin/home/bubbles/groups/{group}/order")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void orderBubbles(@PathVariable String group, @RequestBody AdminBubbleOrderRequest request) {
		homeContentWriteService.orderBubbles(HomePathVariables.group(group), request.ids());
	}
}

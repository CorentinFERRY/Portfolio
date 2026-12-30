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
 * The writes of the home timeline by the admin. Under /api/admin, so the
 * security chain requires the auth cookie and the CSRF token before it runs,
 * and marked as a writer of the home content, so that a refusal is answered
 * without its value.
 */
@HomeContentWrites
@RestController
public class AdminHomeStepController {

	private final HomeContentWriteService homeContentWriteService;

	public AdminHomeStepController(HomeContentWriteService homeContentWriteService) {
		this.homeContentWriteService = homeContentWriteService;
	}

	/** Answers the stored step: its id, which the dashboard needs to change it, and its normalised values. */
	@PostMapping(value = "/api/admin/home/steps", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public AdminHomeResponse.Step createStep(@RequestBody AdminStepRequest request) {
		return homeContentWriteService.createStep(request.type(), request.title(), request.place(), request.detail(),
				request.startYear(), request.startMonth(), request.endYear(), request.endMonth());
	}

	@PutMapping("/api/admin/home/steps/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateStep(@PathVariable String id, @RequestBody AdminStepRequest request) {
		homeContentWriteService.updateStep(HomePathVariables.id(id), request.type(), request.title(), request.place(),
				request.detail(), request.startYear(), request.startMonth(), request.endYear(), request.endMonth());
	}

	@DeleteMapping("/api/admin/home/steps/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteStep(@PathVariable String id) {
		homeContentWriteService.deleteStep(HomePathVariables.id(id));
	}

	/**
	 * Not under /steps: a DELETE on /steps/order would reach the route of one
	 * step and be answered 400, as an unusable id, instead of 405.
	 */
	@PutMapping("/api/admin/home/order/steps")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void orderSteps(@RequestBody AdminOrderRequest request) {
		homeContentWriteService.orderSteps(request.ids());
	}
}

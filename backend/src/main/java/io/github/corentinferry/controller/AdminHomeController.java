package io.github.corentinferry.controller;

import io.github.corentinferry.home.AdminHomeResponse;
import io.github.corentinferry.home.HomeContentWriteService;
import io.github.corentinferry.home.HomeReadService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The home content for the admin dashboard. It sits under /api/admin, so the
 * security chain requires the auth cookie, and the CSRF token for a write,
 * before it runs. Marked as a writer of the home content, so that every
 * route under /api/admin/home answers its errors the same way. Without a
 * profile the read raises HomeUnavailableException, which
 * HomeUnavailableAdvice turns into a 503.
 */
@HomeContentWrites
@RestController
public class AdminHomeController {

	private final HomeReadService homeReadService;
	private final HomeContentWriteService homeContentWriteService;

	public AdminHomeController(HomeReadService homeReadService, HomeContentWriteService homeContentWriteService) {
		this.homeReadService = homeReadService;
		this.homeContentWriteService = homeContentWriteService;
	}

	@GetMapping(value = "/api/admin/home", produces = MediaType.APPLICATION_JSON_VALUE)
	public AdminHomeResponse home() {
		return homeReadService.readForAdmin();
	}

	/**
	 * No consumes: a body that is not JSON gets the 400 invalid_request of
	 * every other route, not a 415.
	 */
	@PutMapping("/api/admin/home/profile")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateProfile(@RequestBody AdminProfileRequest request) {
		homeContentWriteService.updateProfile(request.fullName(), request.status(), request.availability(),
				request.availabilityNote(), request.location(), request.title(), request.presentation(),
				request.email(), request.linkedin(), request.githubUrl(), request.cvLink(), request.workRhythm());
	}
}

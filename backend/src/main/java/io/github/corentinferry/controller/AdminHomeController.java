package io.github.corentinferry.controller;

import io.github.corentinferry.home.AdminHomeResponse;
import io.github.corentinferry.home.HomeReadService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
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

	public AdminHomeController(HomeReadService homeReadService) {
		this.homeReadService = homeReadService;
	}

	@GetMapping(value = "/api/admin/home", produces = MediaType.APPLICATION_JSON_VALUE)
	public AdminHomeResponse home() {
		return homeReadService.readForAdmin();
	}
}

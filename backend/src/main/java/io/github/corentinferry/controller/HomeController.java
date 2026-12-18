package io.github.corentinferry.controller;

import io.github.corentinferry.home.HomeReadService;
import io.github.corentinferry.home.HomeResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public content of the home page. Without a profile the read service
 * raises HomeUnavailableException, which HomeUnavailableAdvice turns into a 503.
 */
@RestController
public class HomeController {

	private final HomeReadService homeReadService;

	public HomeController(HomeReadService homeReadService) {
		this.homeReadService = homeReadService;
	}

	@GetMapping(value = "/api/home", produces = MediaType.APPLICATION_JSON_VALUE)
	public HomeResponse home() {
		return homeReadService.read();
	}
}

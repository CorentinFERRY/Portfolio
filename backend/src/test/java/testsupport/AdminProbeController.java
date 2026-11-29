package testsupport;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for the admin endpoints of a later slice, to prove the protection
 * of /api/admin/**. It lives outside io.github.corentinferry on purpose: under
 * that package, component scanning would add it to every test context.
 */
@RestController
@RequestMapping("/api/admin/probe")
public class AdminProbeController {

	public record ProbeResponse(String status) {
	}

	@GetMapping
	public ProbeResponse read() {
		return new ProbeResponse("ok");
	}

	@PostMapping
	public ProbeResponse write() {
		return new ProbeResponse("ok");
	}
}

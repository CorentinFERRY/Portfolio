package testsupport;

import io.github.corentinferry.controller.HomeContentWrites;
import io.github.corentinferry.controller.StrictJsonBody;
import io.github.corentinferry.home.ContentRules;
import io.github.corentinferry.home.StepType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for the admin endpoints of the home content that will read a
 * strict JSON body (R14 to R17 of slice 11d). Outside io.github.corentinferry
 * on purpose: only the tests that import it see it.
 *
 * <p>The body has one field of each kind the strict settings guard: a number,
 * a text and an enum. The number is an Integer, never an int, and goes through
 * ContentRules.required, as the rule of the admin DTOs asks.
 */
@HomeContentWrites
@RestController
public class StrictBodyProbeController {

	public static final String PATH = "/api/admin/strict-body-probe";

	@StrictJsonBody
	public record ProbeBody(Integer year, String label, StepType kind) {
	}

	@PostMapping(PATH)
	public ResponseEntity<Void> read(@RequestBody ProbeBody body) {
		ContentRules.required("probe.year", body.year());
		return ResponseEntity.noContent().build();
	}
}

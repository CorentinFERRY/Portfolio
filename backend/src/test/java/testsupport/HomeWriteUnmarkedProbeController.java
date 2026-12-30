package testsupport;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The same kind of database failure as {@link HomeWriteProbeController}, from
 * a controller without the marker: it must keep the default handling, so that
 * the handler of the home content writes changes no other endpoint (R10 of
 * slice 11d). The refused query names no value.
 */
@RestController
public class HomeWriteUnmarkedProbeController {

	public static final String PATH = "/api/admin/home-write-unmarked-probe";

	private final JdbcTemplate jdbcTemplate;

	public HomeWriteUnmarkedProbeController(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@PostMapping(PATH)
	public ResponseEntity<Void> refuse() {
		jdbcTemplate.queryForList("SELECT 1 FROM missing_unmarked_probe_table");
		return ResponseEntity.noContent().build();
	}

}

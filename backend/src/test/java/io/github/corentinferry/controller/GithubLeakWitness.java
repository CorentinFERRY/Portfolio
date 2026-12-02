package io.github.corentinferry.controller;

import java.util.List;

/**
 * The fixed witness of a GitHub failure, shared by every endpoint that calls
 * GitHub, so that each one is checked against the same leak. The message mixes
 * an upstream detail, an internal URL and a token; none of it may reach a
 * client.
 */
final class GithubLeakWitness {

	static final String MESSAGE = "sentinel-upstream-detail https://internal.invalid/v1 token=test-token";

	/**
	 * Fragments of the witness searched in a response, plus the name of the
	 * header that carries the token upstream.
	 */
	static final List<String> FORBIDDEN_FRAGMENTS = List.of(
			"sentinel-upstream-detail", "internal.invalid", "test-token", "Authorization");

	private GithubLeakWitness() {
	}
}

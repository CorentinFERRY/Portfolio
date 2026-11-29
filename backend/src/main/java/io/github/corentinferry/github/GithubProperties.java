package io.github.corentinferry.github;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "github")
public class GithubProperties {

	public static final String GITHUB_API_VERSION = "2022-11-28";
	private static final int DEFAULT_CACHE_TTL_MS = 300_000;
	private static final int DEFAULT_CACHE_MAXIMUM_SIZE = 100;
	// One page at the default HTTP limits takes up to 3 s + 10 s; 2 s of margin.
	private static final int DEFAULT_LOAD_TIMEOUT_MS = 15_000;
	private static final int MAX_LOAD_TIMEOUT_MS = 60_000;
	// The single cache key allows one load in flight; the second thread serves Caffeine maintenance.
	private static final int DEFAULT_LOAD_POOL_SIZE = 2;
	private static final int MAX_LOAD_POOL_SIZE = 16;
	private static final int DEFAULT_LOAD_QUEUE_CAPACITY = 10;
	private static final int MAX_LOAD_QUEUE_CAPACITY = 100;

	private final String token;
	private final String owner;
	private final String apiBaseUrl;
	private final int connectTimeout;
	private final int readTimeout;
	private final int cacheTtlMs;
	private final int cacheMaximumSize;
	private final int loadTimeoutMs;
	private final int loadPoolSize;
	private final int loadQueueCapacity;

	public GithubProperties(String token, String owner, String apiBaseUrl, Integer connectTimeout, Integer readTimeout) {
		this(token, owner, apiBaseUrl, connectTimeout, readTimeout,
				DEFAULT_CACHE_TTL_MS, DEFAULT_CACHE_MAXIMUM_SIZE);
	}

	public GithubProperties(String token, String owner, String apiBaseUrl, Integer connectTimeout, Integer readTimeout,
			Integer cacheTtlMs, Integer cacheMaximumSize) {
		this(token, owner, apiBaseUrl, connectTimeout, readTimeout, cacheTtlMs, cacheMaximumSize,
				null, null, null);
	}

	@ConstructorBinding
	public GithubProperties(String token, String owner, String apiBaseUrl, Integer connectTimeout, Integer readTimeout,
			Integer cacheTtlMs, Integer cacheMaximumSize,
			Integer loadTimeoutMs, Integer loadPoolSize, Integer loadQueueCapacity) {
		this.token = token;
		this.owner = owner;
		this.apiBaseUrl = apiBaseUrl != null && !apiBaseUrl.isBlank() ? apiBaseUrl : "https://api.github.com";
		this.connectTimeout = connectTimeout != null ? connectTimeout : 3000;
		this.readTimeout = readTimeout != null ? readTimeout : 10000;
		this.cacheTtlMs = cacheTtlMs != null ? cacheTtlMs : DEFAULT_CACHE_TTL_MS;
		this.cacheMaximumSize = cacheMaximumSize != null ? cacheMaximumSize : DEFAULT_CACHE_MAXIMUM_SIZE;
		this.loadTimeoutMs = loadTimeoutMs != null ? loadTimeoutMs : DEFAULT_LOAD_TIMEOUT_MS;
		this.loadPoolSize = loadPoolSize != null ? loadPoolSize : DEFAULT_LOAD_POOL_SIZE;
		this.loadQueueCapacity = loadQueueCapacity != null ? loadQueueCapacity : DEFAULT_LOAD_QUEUE_CAPACITY;
		validate();
	}

	private void validate() {
		if (owner == null || owner.isBlank()) {
			throw new IllegalStateException("github.owner is required");
		}
		if (!isValidOwner(owner)) {
			throw new IllegalStateException("github.owner is invalid");
		}
		if (token == null || token.isBlank()) {
			throw new IllegalStateException("github.token is required");
		}
		// HttpURLConnection treats a zero timeout as infinite, which would leave a load without any HTTP bound.
		if (connectTimeout <= 0) {
			throw new IllegalStateException("github.connect-timeout must be positive");
		}
		if (readTimeout <= 0) {
			throw new IllegalStateException("github.read-timeout must be positive");
		}
		if (cacheTtlMs <= 0) {
			throw new IllegalStateException("github.cache-ttl-ms must be positive");
		}
		if (cacheMaximumSize <= 0) {
			throw new IllegalStateException("github.cache-maximum-size must be positive");
		}
		if (loadTimeoutMs < 1 || loadTimeoutMs > MAX_LOAD_TIMEOUT_MS) {
			throw new IllegalStateException("github.load-timeout-ms must be between 1 and " + MAX_LOAD_TIMEOUT_MS);
		}
		if (loadPoolSize < 1 || loadPoolSize > MAX_LOAD_POOL_SIZE) {
			throw new IllegalStateException("github.load-pool-size must be between 1 and " + MAX_LOAD_POOL_SIZE);
		}
		if (loadQueueCapacity < 0 || loadQueueCapacity > MAX_LOAD_QUEUE_CAPACITY) {
			throw new IllegalStateException(
					"github.load-queue-capacity must be between 0 and " + MAX_LOAD_QUEUE_CAPACITY);
		}
		validateBaseUrl();
	}

	private boolean isValidOwner(String o) {
		if (o.length() < 1 || o.length() > 39) {
			return false;
		}
		if (o.startsWith("-") || o.endsWith("-")) {
			return false;
		}
		if (o.contains("--")) {
			return false;
		}
		for (int i = 0; i < o.length(); i++) {
			char c = o.charAt(i);
			if (!(Character.isLetterOrDigit(c) || c == '-')) {
				return false;
			}
		}
		return true;
	}

	private void validateBaseUrl() {
		if (apiBaseUrl == null || apiBaseUrl.isBlank()) {
			throw new IllegalStateException("github.api-base-url is required");
		}
		java.net.URI uri;
		try {
			uri = java.net.URI.create(apiBaseUrl);
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("github.api-base-url is invalid");
		}
		String scheme = uri.getScheme();
		String host = uri.getHost();
		if (scheme == null || !(scheme.equals("https") || isLoopbackHost(host))) {
			throw new IllegalStateException("github.api-base-url must use https");
		}
	}

	private boolean isLoopbackHost(String host) {
		if (host == null) {
			return false;
		}
		return host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
	}

	public String getToken() {
		return token;
	}

	public String getOwner() {
		return owner;
	}

	public String getApiBaseUrl() {
		return apiBaseUrl;
	}

	public int getConnectTimeout() {
		return connectTimeout;
	}

	public int getReadTimeout() {
		return readTimeout;
	}

	public int getCacheTtlMs() {
		return cacheTtlMs;
	}

	public int getCacheMaximumSize() {
		return cacheMaximumSize;
	}

	public int getLoadTimeoutMs() {
		return loadTimeoutMs;
	}

	public int getLoadPoolSize() {
		return loadPoolSize;
	}

	public int getLoadQueueCapacity() {
		return loadQueueCapacity;
	}

	@Override
	public String toString() {
		return "GithubProperties{" +
				"token='[REDACTED]'" +
				", owner='" + owner + '\'' +
				", apiBaseUrl='" + apiBaseUrl + '\'' +
				", connectTimeout=" + connectTimeout +
				", readTimeout=" + readTimeout +
				", cacheTtlMs=" + cacheTtlMs +
				", cacheMaximumSize=" + cacheMaximumSize +
				'}';
	}
}

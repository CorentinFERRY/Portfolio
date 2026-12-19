package io.github.corentinferry.config;

import org.springframework.boot.http.converter.autoconfigure.ServerHttpMessageConvertersCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Adds the strict converter to the converters of Spring MVC. A custom
 * converter comes before the defaults, so a marked body is read strictly
 * before the converter of Boot is asked.
 */
@Configuration(proxyBeanMethods = false)
public class StrictJsonConfig {

	@Bean
	ServerHttpMessageConvertersCustomizer strictJsonConverter() {
		return converters -> converters.addCustomConverter(new StrictJsonHttpMessageConverter());
	}
}

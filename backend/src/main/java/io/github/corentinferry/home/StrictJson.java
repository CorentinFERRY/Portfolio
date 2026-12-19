package io.github.corentinferry.home;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

/**
 * The one source of the strict JSON settings, shared by every reader of home
 * content. They refuse what Jackson accepts or converts by default, so that a
 * mistake is never read as something else: a duplicate key, an unknown field,
 * a number for an enum, a float for an integer, or a scalar of another type.
 *
 * <p>A builder, not a mapper: a message converter is built from one.
 */
public final class StrictJson {

	private StrictJson() {
	}

	public static JsonMapper.Builder builder() {
		return JsonMapper.builder()
				.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
				.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
				.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
				.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
				// ALLOW_COERCION_OF_SCALARS does not cover a scalar read as a text.
				.withCoercionConfig(LogicalType.Textual, texts -> texts
						.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
						.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
						.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
	}
}

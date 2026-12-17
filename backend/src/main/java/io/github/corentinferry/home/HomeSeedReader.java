package io.github.corentinferry.home;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

/**
 * Reads the initial home content from a strict JSON file, and turns it into
 * entities that follow the content rules. The position of an element is its
 * index in its list, or in its group for a bubble.
 *
 * <p>The mapper is private to this class: the one of the API stays as it is.
 * It refuses what Jackson accepts or converts by default, so that a mistake
 * in the file is never read as something else.
 *
 * <p>A refusal is a {@link HomeSeedException} without a cause. The exceptions
 * of Jackson are dropped, never chained: their messages quote the content.
 */
@Component
public class HomeSeedReader {

	private static final JsonMapper STRICT_MAPPER = JsonMapper.builder()
			.enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
			.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
			.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
			// ALLOW_COERCION_OF_SCALARS does not cover a scalar read as a text.
			.withCoercionConfig(LogicalType.Textual, texts -> texts
					.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
					.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
					.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
			.build();

	public HomeContent read(Resource file) {
		HomeSeedFile seed = present("document", parse(contentOf(file)));
		return new HomeContent(
				profile(present("profile", seed.profile())),
				bubbles(present("bubbles", seed.bubbles())),
				steps(present("steps", seed.steps())),
				hobbies(present("mainHobbies", seed.mainHobbies())));
	}

	private static byte[] contentOf(Resource file) {
		try {
			return file.getContentAsByteArray();
		}
		catch (IOException unreadable) {
			throw refusal("cannot be read");
		}
	}

	private static HomeSeedFile parse(byte[] content) {
		try {
			return STRICT_MAPPER.readValue(content, HomeSeedFile.class);
		}
		catch (JacksonException refused) {
			TokenStreamLocation location = refused.getLocation();
			throw refusal("unreadable JSON at line " + location.getLineNr() + ", column " + location.getColumnNr());
		}
	}

	private static HomeProfile profile(HomeSeedFile.Profile profile) {
		return checked("profile", () -> new HomeProfile(profile.status(), profile.availability(),
				profile.availabilityNote(), profile.location(), profile.title(), profile.presentation(), profile.email(),
				profile.linkedin(), profile.cvLink(), profile.workRhythm()));
	}

	/** Every group is required, even empty, so that a forgotten one is never taken for an empty one. */
	private static List<HomeBubble> bubbles(Map<BubbleGroup, List<String>> labelsByGroup) {
		List<HomeBubble> bubbles = new ArrayList<>();
		for (BubbleGroup group : BubbleGroup.values()) {
			String place = "bubbles." + group;
			bubbles.addAll(entities(place, present(place, labelsByGroup.get(group)),
					(label, position) -> new HomeBubble(group, label, position)));
		}
		return checked("bubbles", () -> {
			HomeBubbles.requireDistinct(bubbles);
			return bubbles;
		});
	}

	private static List<HomeStep> steps(List<HomeSeedFile.Step> steps) {
		return entities("steps", withoutNull("steps", steps),
				(step, position) -> new HomeStep(step.type(), step.title(), step.place(), step.detail(),
						step.startYear(), step.startMonth(), step.endYear(), step.endMonth(), position));
	}

	private static List<HomeHobby> hobbies(List<HomeSeedFile.Hobby> hobbies) {
		return entities("mainHobbies", withoutNull("mainHobbies", hobbies),
				(hobby, position) -> new HomeHobby(hobby.title(), hobby.description(), position));
	}

	private static <S, E> List<E> entities(String place, List<S> sources, BiFunction<S, Integer, E> constructor) {
		List<E> entities = new ArrayList<>();
		for (S source : sources) {
			int position = entities.size();
			entities.add(checked(at(place, position), () -> constructor.apply(source, position)));
		}
		return entities;
	}

	private static <T> List<T> withoutNull(String place, List<T> elements) {
		for (int index = 0; index < elements.size(); index++) {
			present(at(place, index), elements.get(index));
		}
		return elements;
	}

	private static String at(String place, int index) {
		return place + "[" + index + "]";
	}

	private static <T> T present(String place, T value) {
		if (value == null) {
			throw refusal(place + ": missing");
		}
		return value;
	}

	/** A violation names its field and its rule only, so its message is safe to repeat. */
	private static <T> T checked(String place, Supplier<T> content) {
		try {
			return content.get();
		}
		catch (ContentRuleViolation violation) {
			throw refusal(place + ": " + violation.getMessage());
		}
	}

	private static HomeSeedException refusal(String reason) {
		return new HomeSeedException("initial home content: " + reason);
	}

}

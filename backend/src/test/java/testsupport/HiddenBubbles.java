package testsupport;

import io.github.corentinferry.home.HomeBubble;
import io.github.corentinferry.home.HomeBubbleRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * A spy between the application and its bubbles, for a context started with
 * ProductionContext. It hides one bubble from the lists that the code reads,
 * as if another request had inserted it just after the read, so that only the
 * unique constraint can still refuse a duplicate. Every call, a hidden one
 * included, reaches the real repository, and nothing else is changed.
 *
 * <p>It also sees the exception of each request first, and lets the
 * application answer it: the test then knows who refused, the Java check or
 * the database. No message is ever kept nor written, since it would quote the
 * refused row; the log line only names the types of the chain.
 */
public class HiddenBubbles implements BeanPostProcessor, HandlerExceptionResolver, Ordered {

	private static final Logger LOGGER = LoggerFactory.getLogger(HiddenBubbles.class);
	private static final String CONSTRAINT = "uq_home_bubble_group_label_key";

	private volatile String hiddenLabel;
	private volatile List<String> givenLabels = List.of();
	private volatile Exception refusal;

	/** Hides nothing, and forgets what was seen. */
	public void reset() {
		hiddenLabel = null;
		givenLabels = List.of();
		refusal = null;
	}

	public void hide(String label) {
		hiddenLabel = label;
	}

	/** The labels of the last list given to the application, without the hidden one. */
	public List<String> givenLabels() {
		return givenLabels;
	}

	/**
	 * Who refused the last request: "nobody", "Java" with the type of the
	 * exception, or "the database" with the type and the constraint, and
	 * whether the statement was sent by the commit of the transaction.
	 */
	public String refusedBy() {
		if (refusal == null) {
			return "nobody";
		}
		for (Throwable current = refusal; current != null; current = current.getCause()) {
			if (current instanceof ConstraintViolationException violation) {
				return "the database, " + violation.getClass().getSimpleName() + " on "
						+ knownName(violation.getConstraintName()) + ", at the commit: " + duringCommit(violation);
			}
		}
		return "Java, " + refusal.getClass().getSimpleName();
	}

	@Override
	public Object postProcessAfterInitialization(Object bean, String beanName) {
		if (!(bean instanceof HomeBubbleRepository)) {
			return bean;
		}
		return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {HomeBubbleRepository.class},
				(proxy, method, arguments) -> {
					try {
						return given(method.invoke(bean, arguments));
					}
					catch (InvocationTargetException failure) {
						throw failure.getCause();
					}
				});
	}

	@Override
	public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response, Object handler,
			Exception failure) {
		refusal = failure;
		LOGGER.info("Refusal seen by the spy: {}", typesOf(failure));
		return null;
	}

	/** Before the resolvers of the application, which stop at the first answer. */
	@Override
	public int getOrder() {
		return HIGHEST_PRECEDENCE;
	}

	private Object given(Object result) {
		if (!(result instanceof List<?> list)) {
			return result;
		}
		List<Object> visible = new ArrayList<>(list);
		visible.removeIf(element -> element instanceof HomeBubble bubble && bubble.label().equals(hiddenLabel));
		givenLabels = visible.stream().map(element -> ((HomeBubble) element).label()).toList();
		return visible;
	}

	/** Never the raw name: H2 can put the refused values after it. */
	private static String knownName(String constraintName) {
		return String.valueOf(constraintName).toLowerCase(Locale.ROOT).contains(CONSTRAINT) ? CONSTRAINT
				: "another constraint";
	}

	private static boolean duringCommit(Throwable failure) {
		return Arrays.stream(failure.getStackTrace()).anyMatch(frame -> frame.getMethodName().equals("processCommit"));
	}

	private static String typesOf(Throwable failure) {
		List<String> types = new ArrayList<>();
		for (Throwable current = failure; current != null; current = current.getCause()) {
			types.add(current.getClass().getName());
		}
		return String.join(" <- ", types);
	}

}

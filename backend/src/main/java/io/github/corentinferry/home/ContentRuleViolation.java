package io.github.corentinferry.home;

/**
 * A home content value that breaks a rule. It names the field and the rule
 * only, and never carries a cause: the value may be personal, and a parser's
 * own exception may quote it.
 */
public class ContentRuleViolation extends IllegalArgumentException {

	private final String field;
	private final ContentRule rule;

	public ContentRuleViolation(String field, ContentRule rule) {
		super(field + ": " + rule.code());
		this.field = field;
		this.rule = rule;
	}

	public String field() {
		return field;
	}

	public ContentRule rule() {
		return rule;
	}

}

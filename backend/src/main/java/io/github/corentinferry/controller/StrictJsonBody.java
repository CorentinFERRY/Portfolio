package io.github.corentinferry.controller;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a request body of the admin that is read with the strict JSON
 * settings. The other bodies, the login among them, keep the reading of Boot,
 * so that what slice 9 proved stays as it is.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface StrictJsonBody {
}

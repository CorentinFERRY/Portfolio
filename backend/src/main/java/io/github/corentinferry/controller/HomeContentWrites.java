package io.github.corentinferry.controller;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller that writes the home content. The handler of its write
 * errors applies to the marked controllers only, so that the answers of the
 * other endpoints, which slice 10 proved, stay as they are.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface HomeContentWrites {
}

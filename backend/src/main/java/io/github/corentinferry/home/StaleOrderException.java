package io.github.corentinferry.home;

/** The ids of an order are not exactly those of the stored elements: they changed since the page was read. */
public class StaleOrderException extends RuntimeException {
}

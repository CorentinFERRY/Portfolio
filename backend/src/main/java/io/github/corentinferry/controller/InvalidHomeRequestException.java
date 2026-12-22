package io.github.corentinferry.controller;

/**
 * A path or a body of the admin home that cannot be used. No message on
 * purpose: the rejected value comes from the client and is never repeated.
 */
public class InvalidHomeRequestException extends RuntimeException {
}

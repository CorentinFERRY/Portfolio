package io.github.corentinferry.selection;

/**
 * The id in the path is not a GitHub repository id. Carries no message on
 * purpose: the rejected value comes from the client and is never repeated.
 */
public class InvalidRepositoryIdException extends RuntimeException {
}

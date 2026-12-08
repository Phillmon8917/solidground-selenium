package io.github.phillmon.selenium.api;

/** Thrown when a request cannot be sent or its response cannot be read. */
public class ApiException extends RuntimeException {
    public ApiException(String message) {
        super(message);
    }

    public ApiException(String message, Throwable cause) {
        super(message, cause);
    }
}

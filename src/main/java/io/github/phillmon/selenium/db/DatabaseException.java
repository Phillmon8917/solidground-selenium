package io.github.phillmon.selenium.db;

/** Thrown when a database call fails; the cause is the driver's SQLException. */
public class DatabaseException extends RuntimeException {
    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }

    public DatabaseException(String message) {
        super(message);
    }
}

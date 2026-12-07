package io.github.phillmon.selenium.driver;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a test class or method that needs a browser from
 * {@link SolidDriverListener}. TestNG applies listeners to the whole
 * suite, so the listener only starts browsers for tests that ask for one
 * this way (or for classes that declare the listener themselves), and
 * never slows down unit tests in the same run.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Inherited
public @interface SolidBrowser {
}

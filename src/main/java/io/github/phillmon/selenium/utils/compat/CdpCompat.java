package io.github.phillmon.selenium.utils.compat;

import org.openqa.selenium.devtools.Command;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Optional;

/**
 * Builds Chrome DevTools commands in a way that survives Selenium
 * upgrades. Selenium generates its DevTools classes from Chrome's
 * protocol, and Chrome regularly adds optional parameters, which changes
 * the Java method signatures between Selenium releases. Calling them
 * through this helper fills any extra optional parameters with
 * {@code Optional.empty()}, so SolidGround works with the Selenium
 * version your project chose instead of only the one it was built with.
 */
public final class CdpCompat {
    private CdpCompat() {
    }

    /**
     * Builds a DevTools command by name.
     *
     * @param domain     a generated domain class, such as {@code org.openqa.selenium.devtools.latest.page.Page}
     * @param methodName the command, such as {@code startScreencast}
     * @param leading    the arguments to pass first; parameters after them must be Optionals and get empty
     * @param <T>        the command's result type
     * @return the command, ready for {@code devTools.send(...)}
     * @throws IllegalStateException if no compatible method exists in this Selenium version
     */
    @SuppressWarnings("unchecked")
    public static <T> Command<T> command(Class<?> domain, String methodName, Object... leading) {
        Method best = null;
        for (Method m : domain.getMethods()) {
            if (!m.getName().equals(methodName) || !Modifier.isStatic(m.getModifiers())
                    || m.getParameterCount() < leading.length || !fits(m, leading)) {
                continue;
            }
            if (best == null || m.getParameterCount() < best.getParameterCount()) {
                best = m;
            }
        }
        if (best == null) {
            throw new IllegalStateException(domain.getSimpleName() + "." + methodName
                    + " is not available in this Selenium version");
        }
        Object[] args = Arrays.copyOf(leading, best.getParameterCount());
        for (int i = leading.length; i < args.length; i++) {
            args[i] = Optional.empty();
        }
        try {
            return (Command<T>) best.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not build DevTools command " + methodName, e);
        }
    }

    private static boolean fits(Method m, Object[] leading) {
        Class<?>[] types = m.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (i < leading.length) {
                if (leading[i] != null && !types[i].isInstance(leading[i])) {
                    return false;
                }
            } else if (types[i] != Optional.class) {
                return false;
            }
        }
        return true;
    }
}

package io.github.phillmon.selenium.modulars.network.capture;

import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Records the fetch and XMLHttpRequest calls a page makes by wrapping
 * both inside the page. Works in every browser WebDriver can drive,
 * Safari included, and needs no DevTools or BiDi support. It sees only
 * calls made by page scripts (not the page load itself), and its record
 * resets when the page navigates unless it was installed as a BiDi
 * preload script, which {@link NetworkCaptures} does when it can.
 *
 * <p>The recorder keeps at most {@value #MAX_ENTRIES} calls and the
 * first {@value #MAX_BODY_CHARS} characters of each body, so a chatty
 * page cannot grow the browser's memory without limit.</p>
 */
final class InPageNetworkCapture implements NetworkCapture {
    static final int MAX_ENTRIES = 300;
    static final int MAX_BODY_CHARS = 1_000_000;

    /**
     * Installs the recorder once per page. Written as a function
     * declaration so the same text can be used as a BiDi preload script.
     */
    static final String RECORDER = "() => {"
            + "if (window.__solidGroundNet) { return; }"
            + "const store = { seq: 0, entries: [] };"
            + "Object.defineProperty(window, '__solidGroundNet', { value: store, enumerable: false });"
            + "const MAX = " + MAX_ENTRIES + ", MAXBODY = " + MAX_BODY_CHARS + ";"
            + "const push = (e) => { store.entries.push(e); if (store.entries.length > MAX) store.entries.shift(); };"
            + "const cut = (t) => (typeof t === 'string' && t.length > MAXBODY) ? t.slice(0, MAXBODY) : t;"
            + "const origFetch = window.fetch;"
            + "if (origFetch) {"
            + "  window.fetch = function (input, init) {"
            + "    const method = ((init && init.method) || (input && input.method) || 'GET').toUpperCase();"
            + "    return origFetch.apply(this, arguments).then((res) => {"
            + "      const entry = { id: 'p' + (++store.seq), url: res.url, method: method, status: res.status, body: null };"
            + "      push(entry);"
            + "      try { res.clone().text().then((t) => { entry.body = cut(t); }, () => {}); } catch (ignored) {}"
            + "      return res;"
            + "    });"
            + "  };"
            + "}"
            + "const OrigXhr = window.XMLHttpRequest;"
            + "if (OrigXhr) {"
            + "  const open = OrigXhr.prototype.open, send = OrigXhr.prototype.send;"
            + "  OrigXhr.prototype.open = function (method, url) { this.__sgMethod = String(method || 'GET').toUpperCase(); return open.apply(this, arguments); };"
            + "  OrigXhr.prototype.send = function () {"
            + "    this.addEventListener('loadend', () => {"
            + "      let body = null;"
            + "      try { if (this.responseType === '' || this.responseType === 'text') body = cut(this.responseText); } catch (ignored) {}"
            + "      push({ id: 'p' + (++store.seq), url: this.responseURL, method: this.__sgMethod || 'GET', status: this.status, body: body });"
            + "    });"
            + "    return send.apply(this, arguments);"
            + "  };"
            + "}"
            + "}";

    private static final org.openqa.selenium.json.Json JSON = new org.openqa.selenium.json.Json();

    private final JavascriptExecutor js;

    InPageNetworkCapture(WebDriver driver) {
        if (!(driver instanceof JavascriptExecutor executor)) {
            throw new IllegalArgumentException("The in-page network recorder needs a JavascriptExecutor driver");
        }
        this.js = executor;
        install();
    }

    /** Installs the recorder on the current page if it is not there yet, for example after a navigation. */
    void install() {
        try {
            js.executeScript(INSTALL, "(" + RECORDER + ")();");
        } catch (RuntimeException ignored) {
            // a page that is mid-navigation rejects scripts; the next read retries
        }
    }

    /**
     * The page's own window. Firefox runs WebDriver scripts in an isolated
     * sandbox whose window changes are invisible to the page, so the page
     * window is reached through wrappedJSObject there; other browsers run
     * scripts in the page already.
     */
    private static final String PAGE_WINDOW = "var w = window.wrappedJSObject || window;";

    /**
     * Adds the recorder as a script element, so it runs in the page's own
     * context in every browser. If the page's Content-Security-Policy
     * blocks inline scripts, it falls back to running the recorder
     * directly, which works wherever scripts already run in the page.
     */
    private static final String INSTALL = PAGE_WINDOW
            + "if (w.__solidGroundNet) { return; }"
            + "try { var s = document.createElement('script'); s.textContent = arguments[0];"
            + "  (document.head || document.documentElement).appendChild(s); s.remove(); } catch (e) {}"
            + "if (!w.__solidGroundNet) { (0, eval)(arguments[0]); }";

    @Override
    public String name() {
        return "in-page";
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<CapturedExchange> exchanges() {
        install();
        List<CapturedExchange> result = new ArrayList<>();
        for (Map<String, Object> entry : readEntries()) {
            Object status = entry.get("status");
            result.add(new CapturedExchange(String.valueOf(entry.get("id")), (String) entry.get("url"),
                    (String) entry.get("method"), status instanceof Number n ? n.intValue() : 0));
        }
        return result;
    }

    @Override
    public Optional<String> body(CapturedExchange exchange) {
        for (Map<String, Object> entry : readEntries()) {
            if (exchange.getId().equals(String.valueOf(entry.get("id")))) {
                Object body = entry.get("body");
                return body == null ? Optional.empty() : Optional.of(body.toString());
            }
        }
        return Optional.empty();
    }

    /**
     * Finds the body of the most recent recorded call with the same url,
     * method and status, used to give body checks to captures such as
     * BiDi that see the call but not its body.
     */
    Optional<String> bodyMatching(CapturedExchange exchange) {
        List<Map<String, Object>> entries = readEntries();
        for (int i = entries.size() - 1; i >= 0; i--) {
            Map<String, Object> entry = entries.get(i);
            Object status = entry.get("status");
            boolean same = exchange.getUrl().equals(entry.get("url"))
                    && exchange.getMethod().equalsIgnoreCase(String.valueOf(entry.get("method")))
                    && status instanceof Number n && n.intValue() == exchange.getStatus();
            if (same && entry.get("body") != null) {
                return Optional.of(entry.get("body").toString());
            }
        }
        return Optional.empty();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readEntries() {
        try {
            Object json = js.executeScript(PAGE_WINDOW
                    + "return JSON.stringify(w.__solidGroundNet ? w.__solidGroundNet.entries : []);");
            Object raw = json == null ? List.of() : JSON.toType(json.toString(), Object.class);
            if (raw instanceof List<?> list) {
                List<Map<String, Object>> entries = new ArrayList<>();
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        entries.add((Map<String, Object>) map);
                    }
                }
                return entries;
            }
        } catch (RuntimeException ignored) {
            // page navigating or closed
        }
        return List.of();
    }

    @Override
    public boolean supportsBodies() {
        return true;
    }

    @Override
    public void clear() {
        try {
            js.executeScript(PAGE_WINDOW + "if (w.__solidGroundNet) { w.__solidGroundNet.entries.length = 0; }");
        } catch (RuntimeException ignored) {
            // nothing to clear on a page that is gone
        }
    }

    @Override
    public void close() {
        clear();
    }
}

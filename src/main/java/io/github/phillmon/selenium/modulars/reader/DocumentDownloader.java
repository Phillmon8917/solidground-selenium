package io.github.phillmon.selenium.modulars.reader;

import io.github.phillmon.selenium.utils.logging.LoggerUtil;
import io.github.phillmon.selenium.utils.timeout.TimeoutUtil;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.WebDriver;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Works out the url of a document based on a DocumentSource and downloads
 * it to a local file, reusing the browser's own cookies so documents
 * behind a login still download correctly. Every document reader (Excel,
 * PDF, text, Word) shares one of these to fetch files before reading
 * them. Session cookies are only forwarded when the download url shares
 * the browser's current host, so a document url on a different origin
 * never gets sent the browser session's cookies. Downloaded files are
 * locked down to owner-only permissions on platforms that support it, so
 * documents that may contain sensitive data are not left readable by
 * other users on a shared machine.
 */
public class DocumentDownloader {
    private static final boolean SUPPORTS_POSIX_PERMISSIONS =
            FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    private final WebDriver driver;
    private final Path defaultDirectory;
    private final Duration requestTimeout;
    private final long maxDownloadBytes;

    /** Downloads larger than this are refused unless a different limit is given: 200 MB. */
    public static final long DEFAULT_MAX_DOWNLOAD_BYTES = 200L * 1024 * 1024;

    /**
     * Creates the downloader using the system's temp folder as the
     * default download directory and a request timeout of 30 seconds.
     * Expects the WebDriver for the current browser session.
     *
     * @param driver the WebDriver for the current browser session
     */
    public DocumentDownloader(WebDriver driver) {
        this(driver, Path.of(System.getProperty("java.io.tmpdir")), Duration.ofSeconds(30));
    }

    /**
     * Creates the downloader with a custom default download directory and
     * a request timeout of 30 seconds. Expects the WebDriver for the
     * current browser session and the folder documents should be saved
     * into by default.
     *
     * @param driver           the WebDriver for the current browser session
     * @param defaultDirectory the folder documents should be saved into by default
     */
    public DocumentDownloader(WebDriver driver, Path defaultDirectory) {
        this(driver, defaultDirectory, Duration.ofSeconds(30));
    }

    /**
     * Creates the downloader with a custom default download directory and
     * a custom request timeout. Expects the WebDriver for the current
     * browser session, the folder documents should be saved into by
     * default, and how long to wait for a download request to complete.
     * Creates the default directory immediately if it does not already
     * exist.
     *
     * @param driver           the WebDriver for the current browser session
     * @param defaultDirectory the folder documents should be saved into by default
     * @param requestTimeout   how long to wait for a download request to complete
     */
    public DocumentDownloader(WebDriver driver, Path defaultDirectory, Duration requestTimeout) {
        this(driver, defaultDirectory, requestTimeout, DEFAULT_MAX_DOWNLOAD_BYTES);
    }

    /**
     * Creates the downloader with a custom default download directory,
     * request timeout and maximum download size. A download that grows
     * past the maximum is stopped and its partial file removed, so a
     * misbehaving or hostile server cannot fill the disk.
     *
     * @param driver           the WebDriver for the current browser session
     * @param defaultDirectory the folder documents should be saved into by default
     * @param requestTimeout   how long to wait for a download request to complete
     * @param maxDownloadBytes the largest download accepted, in bytes
     */
    public DocumentDownloader(WebDriver driver, Path defaultDirectory, Duration requestTimeout, long maxDownloadBytes) {
        if (maxDownloadBytes <= 0) {
            throw new IllegalArgumentException("maxDownloadBytes must be positive");
        }
        this.driver = driver;
        this.defaultDirectory = defaultDirectory;
        this.requestTimeout = TimeoutUtil.adjust(requestTimeout);
        this.maxDownloadBytes = maxDownloadBytes;
        createDirectory(defaultDirectory);
    }

    /**
     * Resolves a document source into a local file, saving it into the
     * default download directory if a download is needed. Expects the
     * document source, the file extension to use for the saved file, and
     * the name of the calling method for logging. Returns the path to the
     * resulting file, which may be the source's existing path if it
     * already pointed at one.
     *
     * @param source        the document source to resolve
     * @param fileExtension the file extension to use for the saved file, without a leading dot
     * @param methodName    the name of the calling method, for logging
     * @return the path to the resulting file
     */
    public Path resolve(DocumentSource source, String fileExtension, String methodName) {
        return resolve(source, fileExtension, defaultDirectory, methodName);
    }

    /**
     * Resolves a document source into a local file, saving it into the
     * given directory if a download is needed. Expects the document
     * source, the file extension to use for the saved file, the
     * directory to save into, and the name of the calling method for
     * logging. Returns the path to the resulting file, which may be the
     * source's existing path if it already pointed at one.
     *
     * @param source          the document source to resolve
     * @param fileExtension   the file extension to use for the saved file, without a leading dot
     * @param targetDirectory the directory to save the document into
     * @param methodName      the name of the calling method, for logging
     * @return the path to the resulting file
     */
    public Path resolve(DocumentSource source, String fileExtension, Path targetDirectory, String methodName) {
        if (source.hasExistingPath()) {
            LoggerUtil.info(methodName + " using existing file path: " + source.getExistingPath());
            return source.getExistingPath();
        }

        createDirectory(targetDirectory);
        String url = resolveUrl(source, methodName);
        Path targetPath = targetDirectory.resolve(UniqueFileNames.generate("document", fileExtension));
        fetchToFile(url, targetPath, methodName);
        return targetPath;
    }

    /**
     * Works out the url to download the document from, based on how the
     * source was created: a direct url, the current tab's url, or a url
     * captured from a new tab opened by the source's trigger action.
     * Expects the document source and the name of the calling method for
     * logging. Returns the resolved url. Throws a ReaderException if a
     * trigger action was given but it did not open a new tab or window.
     */
    private String resolveUrl(DocumentSource source, String methodName) {
        if (source.getTriggerAction() == null) {
            return source.getUrl() != null ? source.getUrl() : driver.getCurrentUrl();
        }

        Set<String> handlesBefore = driver.getWindowHandles();
        source.getTriggerAction().run();

        Set<String> handlesAfter = new HashSet<>(driver.getWindowHandles());
        handlesAfter.removeAll(handlesBefore);

        if (handlesAfter.isEmpty()) {
            throw new ReaderException(methodName + " - trigger action did not open a new tab/window");
        }

        String newHandle = handlesAfter.iterator().next();
        String originalHandle = driver.getWindowHandle();

        driver.switchTo().window(newHandle);
        String url = driver.getCurrentUrl();
        LoggerUtil.info(methodName + " captured document url from new tab: " + redact(url));

        if (source.isCloseTabAfterCapture()) {
            driver.close();
            driver.switchTo().window(originalHandle);
        }

        return url;
    }

    /**
     * Downloads the bytes at a url and writes them to a file, sending the
     * browser's current cookies along with the request so documents that
     * need the user to be logged in still download correctly. Expects
     * the url to download from, the path to save the file to, and the
     * name of the calling method for logging. Throws a ReaderException if
     * the request fails, if the response status is not in the 200 to 299
     * range, or if the download is interrupted.
     */
    private void fetchToFile(String url, Path targetPath, String methodName) {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(requestTimeout).build();

            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(requestTimeout)
                    .GET();

            String cookieHeader = buildCookieHeader(url, methodName);
            if (!cookieHeader.isEmpty()) {
                requestBuilder.header("Cookie", cookieHeader);
            }

            HttpResponse<java.io.InputStream> response =
                    client.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());

            try (java.io.InputStream body = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new ReaderException(methodName + " - failed to fetch document: HTTP "
                            + response.statusCode() + " for url: " + redact(url));
                }
                long declared = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                if (declared > maxDownloadBytes) {
                    throw new ReaderException(methodName + " - document is " + declared
                            + " bytes, larger than the " + maxDownloadBytes + " byte limit: " + redact(url));
                }
                createOwnerOnlyFile(targetPath);
                copyWithLimit(body, targetPath, methodName, url);
            }
            LoggerUtil.info(methodName + " downloaded document to: " + targetPath);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ReaderException(methodName + " - failed to download document from url: " + redact(url), e);
        }
    }

    /**
     * Builds a Cookie header value out of every cookie currently held by
     * the browser session, so a downloaded document can be requested with
     * the same session the browser is using. Only attaches cookies when
     * the download url's host matches the browser's current host: the
     * browser's cookies belong to whatever site it currently has loaded,
     * so forwarding them to a url on a different host would leak that
     * session to an unrelated origin. Expects the url about to be
     * downloaded from and the name of the calling method, for logging.
     */
    private String buildCookieHeader(String url, String methodName) {
        if (!isSameHostAsBrowser(url)) {
            LoggerUtil.warning(methodName + " - download url's host differs from the browser's "
                    + "current origin; not forwarding session cookies to avoid leaking them to a "
                    + "different origin: " + redact(url));
            return "";
        }

        URI target = URI.create(url);
        boolean secureTarget = "https".equalsIgnoreCase(target.getScheme());
        String path = target.getRawPath() == null || target.getRawPath().isEmpty() ? "/" : target.getRawPath();
        List<Cookie> cookies = new ArrayList<>(driver.manage().getCookies());
        return cookies.stream()
                .filter(cookie -> secureTarget || !cookie.isSecure())
                .filter(cookie -> cookie.getExpiry() == null || cookie.getExpiry().after(new java.util.Date()))
                .filter(cookie -> pathMatches(path, cookie.getPath()))
                .map(cookie -> cookie.getName() + "=" + cookie.getValue())
                .collect(Collectors.joining("; "));
    }

    /**
     * Checks whether the given url's host matches the host of the page
     * currently open in the browser. Returns false, rather than throwing,
     * if either url cannot be parsed or has no host, so an unusual
     * current url (such as about:blank) safely results in cookies not
     * being forwarded instead of an exception.
     */
    private boolean isSameHostAsBrowser(String url) {
        try {
            URI target = URI.create(url);
            URI browser = URI.create(driver.getCurrentUrl());
            if (target.getHost() == null || !target.getHost().equalsIgnoreCase(browser.getHost())) {
                return false;
            }
            // Never downgrade: a session opened over https must not have its
            // cookies sent to a plain http url, where they travel unencrypted.
            String targetScheme = String.valueOf(target.getScheme()).toLowerCase(java.util.Locale.ROOT);
            String browserScheme = String.valueOf(browser.getScheme()).toLowerCase(java.util.Locale.ROOT);
            if (!targetScheme.equals(browserScheme)) {
                return false;
            }
            return effectivePort(target) == effectivePort(browser);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    /** Applies the RFC 6265 path-match rule so cookies scoped to one path are not sent to another. */
    static boolean pathMatches(String requestPath, String cookiePath) {
        if (cookiePath == null || cookiePath.isEmpty() || cookiePath.equals("/")) {
            return true;
        }
        if (requestPath.equals(cookiePath)) {
            return true;
        }
        return requestPath.startsWith(cookiePath)
                && (cookiePath.endsWith("/") || requestPath.charAt(cookiePath.length()) == '/');
    }

    /** Removes the query string and fragment, which often carry tokens, before a url is logged. */
    static String redact(String url) {
        if (url == null) {
            return null;
        }
        int cut = url.length();
        int q = url.indexOf('?');
        int h = url.indexOf('#');
        if (q >= 0) cut = Math.min(cut, q);
        if (h >= 0) cut = Math.min(cut, h);
        return cut < url.length() ? url.substring(0, cut) + "?[redacted]" : url;
    }

    /**
     * Creates the target file with owner-only permissions from the start,
     * where POSIX permissions exist, so there is no moment when another
     * user on the machine could read it.
     */
    private void createOwnerOnlyFile(Path file) throws IOException {
        if (SUPPORTS_POSIX_PERMISSIONS) {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            Files.createFile(file);
        }
    }

    /** Streams the body to disk, stopping and deleting the file once it passes the size limit. */
    private void copyWithLimit(java.io.InputStream in, Path target, String methodName, String url) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long total = 0;
        try (java.io.OutputStream out = Files.newOutputStream(target, java.nio.file.StandardOpenOption.WRITE)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxDownloadBytes) {
                    throw new ReaderException(methodName + " - download passed the " + maxDownloadBytes
                            + " byte limit: " + redact(url));
                }
                out.write(buffer, 0, read);
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(target);
            throw e;
        }
    }

    /**
     * Deletes a downloaded file if it still exists. Expects the path to
     * the file and the name of the calling method for logging. Throws a
     * ReaderException if the file exists but cannot be deleted.
     *
     * @param filePath   the path to the file to delete
     * @param methodName the name of the calling method, for logging
     */
    public void delete(Path filePath, String methodName) {
        try {
            boolean deleted = Files.deleteIfExists(filePath);
            LoggerUtil.info(deleted
                    ? methodName + " deleted file: " + filePath
                    : methodName + " file already absent, nothing to delete: " + filePath);
        } catch (IOException e) {
            throw new ReaderException(methodName + " - failed to delete file: " + filePath, e);
        }
    }

    /**
     * Creates a directory, including any missing parent folders, if it
     * does not already exist. Expects the directory to create. Throws a
     * ReaderException if the directory cannot be created.
     */
    private void createDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new ReaderException("Could not create directory: " + directory, e);
        }
    }
}

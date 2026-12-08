package io.github.phillmon.selenium.utils.features;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Checks for optional libraries at run time. SolidGround marks heavy
 * libraries (Apache POI, PDFBox, Allure, Monte Media) as optional, so a
 * project only downloads what it uses and keeps control of their
 * versions. When a feature needs a library that is missing, the error
 * names the exact dependency to add instead of failing with
 * NoClassDefFoundError.
 */
public final class Features {
    private static final Map<String, Boolean> CACHE = new ConcurrentHashMap<>();

    /** Apache POI, for Excel and Word reading. */
    public static final Feature POI = new Feature("org.apache.poi.ss.usermodel.WorkbookFactory",
            "org.apache.poi:poi-ooxml", "Excel and Word reading");
    /** Apache PDFBox 3, for PDF reading. */
    public static final Feature PDFBOX = new Feature("org.apache.pdfbox.Loader",
            "org.apache.pdfbox:pdfbox (3.x)", "PDF reading");
    /** Allure, for report attachments. */
    public static final Feature ALLURE = new Feature("io.qameta.allure.Allure",
            "io.qameta.allure:allure-testng", "Allure report attachments");
    /** Monte Media, for writing AVI video files. */
    public static final Feature MONTE = new Feature("org.monte.media.avi.AVIOutputStream",
            "ch.randelshofer:org.monte.media", "video recording");

    private Features() {
    }

    /**
     * @param className a fully qualified class name
     * @return whether the class can be loaded
     */
    public static boolean isPresent(String className) {
        return CACHE.computeIfAbsent(className, name -> {
            try {
                Class.forName(name, false, Features.class.getClassLoader());
                return true;
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        });
    }

    /** An optional library and the feature that needs it. */
    public static final class Feature {
        private final String probeClass;
        private final String artifact;
        private final String description;

        Feature(String probeClass, String artifact, String description) {
            this.probeClass = probeClass;
            this.artifact = artifact;
            this.description = description;
        }

        /** @return whether the library is on the classpath */
        public boolean isPresent() {
            return Features.isPresent(probeClass);
        }

        /** @throws MissingFeatureException naming the dependency to add, if the library is missing */
        public void require() {
            if (!isPresent()) {
                throw new MissingFeatureException(description + " needs " + artifact
                        + " on the classpath. Add it to your pom.xml or build.gradle; SolidGround keeps it optional "
                        + "so you control its version.");
            }
        }
    }

    /** Thrown when a feature is used without the optional library it needs. */
    public static final class MissingFeatureException extends RuntimeException {
        public MissingFeatureException(String message) {
            super(message);
        }
    }
}

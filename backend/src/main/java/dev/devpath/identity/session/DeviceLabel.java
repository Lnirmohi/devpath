package dev.devpath.identity.session;

/** Cosmetic "Browser on OS" label from the User-Agent (ADR-0016). It must never drive a security decision. */
public final class DeviceLabel {

    public static final String UNKNOWN = "Unknown device";
    public static final int MAX_USER_AGENT_LENGTH = 512;

    private DeviceLabel() {}

    public static String from(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return UNKNOWN;
        }
        String browser = browser(userAgent);
        String os = os(userAgent);
        if (browser == null && os == null) {
            return UNKNOWN;
        }
        return (browser == null ? "Browser" : browser) + " on " + (os == null ? "unknown system" : os);
    }

    /** The stored copy is cut to a fixed size so a huge header cannot bloat the table. */
    public static String truncate(String userAgent) {
        if (userAgent == null) {
            return null;
        }
        return userAgent.length() <= MAX_USER_AGENT_LENGTH ? userAgent : userAgent.substring(0, MAX_USER_AGENT_LENGTH);
    }

    // Order matters: Edge and Opera also say "Chrome", and Chrome also says "Safari".
    private static String browser(String ua) {
        if (ua.contains("Edg/") || ua.contains("EdgA/") || ua.contains("EdgiOS/")) {
            return "Edge";
        }
        if (ua.contains("OPR/")) {
            return "Opera";
        }
        if (ua.contains("Firefox/") || ua.contains("FxiOS/")) {
            return "Firefox";
        }
        if (ua.contains("Chrome/") || ua.contains("CriOS/")) {
            return "Chrome";
        }
        if (ua.contains("Safari/")) {
            return "Safari";
        }
        return null;
    }

    // iOS user agents say "like Mac OS X", and Android says "Linux", so those are checked first.
    private static String os(String ua) {
        if (ua.contains("iPhone") || ua.contains("iPad")) {
            return "iOS";
        }
        if (ua.contains("Android")) {
            return "Android";
        }
        if (ua.contains("Windows")) {
            return "Windows";
        }
        if (ua.contains("Macintosh") || ua.contains("Mac OS X")) {
            return "macOS";
        }
        if (ua.contains("CrOS")) {
            return "ChromeOS";
        }
        if (ua.contains("Linux")) {
            return "Linux";
        }
        return null;
    }
}

package dev.axonia.broker.domain;

import java.util.List;
import java.util.Optional;

/**
 * What a browser said about itself, reduced to the two facts a member can recognise a session by.
 *
 * <p>
 * Absent rather than guessed: {@link #of} answers empty for an agent it cannot read, and the page says so in as many
 * words. A security page that fills a blank with a plausible label is worse than one that admits the blank, because a
 * member deciding whether to end a session cannot tell the invented row from the observed one.
 *
 * <p>
 * No version numbers. A version is the part of a user agent that browsers freeze, misreport, or drop first, so
 * precision here would be precision that is often wrong.
 *
 * <p>
 * <b>The tables below are ordered, and the order is the whole correctness argument.</b> Every Chromium agent ends in
 * {@code Safari/…} and several also carry {@code Chrome/} (Edge, Samsung Internet, Vivaldi, Opera) or {@code Safari/}
 * alone (Opera on iOS), so a table walked in any other order labels most callers "Safari" or "Chrome" while each
 * individual entry still looks right. A browser that names itself in its own user agent is read as what it named
 * itself; only a browser that does not identify itself falls through to the engine it is built on. The iOS entries come
 * first for the same reason: Chrome, Firefox, Edge and Opera on iOS are Safari underneath and announce themselves only
 * as {@code CriOS}/{@code FxiOS}/{@code EdgiOS}/{@code OPT}. Platform side: Android's agent contains {@code Linux}, so
 * it must be tested first.
 *
 * <p>
 * One case is knowingly wrong and cannot be fixed here: an iPad in desktop mode sends an agent indistinguishable from
 * macOS Safari and will read {@code Safari on macOS}. That is what the browser claims, and this value never claims more
 * than the browser does. Brave is the same story by the browser's own choice: it deliberately does not identify itself
 * in the user agent, so it is read as Chrome, which is reporting what the browser said rather than overriding it.
 */
public record DeviceLabel(String value) {

    /** A user agent is a caller-controlled header of unbounded length; only the leading bytes are ever read. */
    private static final int MAX_USER_AGENT = 512;

    private record Signature(String needle, String name) {
    }

    private static final List<Signature> BROWSERS = List.of(new Signature("EdgiOS/", "Edge"),
            new Signature("OPT/", "Opera"), new Signature("CriOS/", "Chrome"), new Signature("FxiOS/", "Firefox"),
            new Signature("EdgA/", "Edge"), new Signature("SamsungBrowser/", "Samsung Internet"),
            new Signature("Vivaldi/", "Vivaldi"), new Signature("OPR/", "Opera"), new Signature("Edg/", "Edge"),
            new Signature("Chrome/", "Chrome"), new Signature("Firefox/", "Firefox"),
            new Signature("Safari/", "Safari"));

    private static final List<Signature> PLATFORMS = List.of(new Signature("Android", "Android"),
            new Signature("iPhone", "iOS"), new Signature("iPad", "iPadOS"), new Signature("Windows", "Windows"),
            new Signature("Macintosh", "macOS"), new Signature("CrOS", "ChromeOS"), new Signature("Linux", "Linux"));

    public static Optional<DeviceLabel> of(String userAgent) {

        if (userAgent == null || userAgent.isBlank()) {
            return Optional.empty();
        }
        var read = userAgent.length() <= MAX_USER_AGENT ? userAgent : userAgent.substring(0, MAX_USER_AGENT);
        return joined(firstMatch(BROWSERS, read), firstMatch(PLATFORMS, read)).map(DeviceLabel::new);
    }

    private static Optional<String> joined(Optional<String> browser, Optional<String> platform) {

        if (browser.isPresent() && platform.isPresent()) {
            return Optional.of(browser.get() + " on " + platform.get());
        }
        return browser.or(() -> platform);
    }

    private static Optional<String> firstMatch(List<Signature> signatures, String userAgent) {

        return signatures.stream().filter(signature -> userAgent.contains(signature.needle())).findFirst()
                .map(Signature::name);
    }
}

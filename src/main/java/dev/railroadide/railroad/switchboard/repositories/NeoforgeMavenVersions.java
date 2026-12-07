package dev.railroadide.railroad.switchboard.repositories;

import dev.railroadide.railroad.Railroad;
import okhttp3.Request;
import okhttp3.Response;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads NeoForge versions straight from the NeoForged Maven repository. Used when Switchboard cannot answer, so that
 * NeoForge projects can still be created.
 */
public final class NeoforgeMavenVersions {
    /**
     * The Maven metadata listing every published NeoForge version.
     */
    public static final String METADATA_URL = "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml";
    /**
     * Orders NeoForge versions from newest to oldest by their numeric parts.
     */
    public static final Comparator<String> NEWEST_FIRST = NeoforgeMavenVersions::compareNumbers;

    private static final Pattern VERSION_TAG = Pattern.compile("<version>([^<]+)</version>");
    private static final Duration CACHE_TIME = Duration.ofHours(12);
    private static final Object LOCK = new Object();

    private static CompletableFuture<List<String>> cached;
    private static Instant cachedAt = Instant.MIN;

    private NeoforgeMavenVersions() {
    }

    /**
     * Fetches every published NeoForge version, newest first, reusing the answer for a while.
     *
     * @return a future holding the versions
     */
    public static CompletableFuture<List<String>> fetchAll() {
        synchronized (LOCK) {
            boolean fresh = cached != null && !cached.isCompletedExceptionally()
                && cachedAt.plus(CACHE_TIME).isAfter(Instant.now());
            if (!fresh) {
                cached = CompletableFuture.supplyAsync(NeoforgeMavenVersions::download);
                cachedAt = Instant.now();
            }

            return cached;
        }
    }

    /**
     * Picks the versions built for a Minecraft version, newest first.
     *
     * @param versions all NeoForge versions
     * @param minecraftVersionId the Minecraft version, such as {@code 1.21.1} or {@code 26.1}
     * @return the matching versions
     */
    public static List<String> versionsFor(List<String> versions, String minecraftVersionId) {
        return versions.stream()
            .filter(version -> minecraftVersionOf(version).filter(minecraftVersionId::equals).isPresent())
            .sorted(NEWEST_FIRST)
            .toList();
    }

    /**
     * Picks the newest version from a list.
     *
     * @param versions the versions to choose from
     * @param includePrereleases whether beta and alpha builds may be chosen
     * @return the newest version, or null when none qualifies
     */
    public static String latest(List<String> versions, boolean includePrereleases) {
        return versions.stream()
            .filter(version -> includePrereleases || !isPrerelease(version))
            .min(NEWEST_FIRST)
            .orElse(null);
    }

    /**
     * Tells whether a version is a beta or alpha build.
     *
     * @param version the NeoForge version
     * @return whether it is a prerelease
     */
    public static boolean isPrerelease(String version) {
        return version.contains("-");
    }

    /**
     * Works out which Minecraft version a NeoForge version targets. Versions up to 21.x use
     * {@code MINOR.PATCH.BUILD} for Minecraft {@code 1.MINOR.PATCH}; later ones use {@code YEAR.DROP.HOTFIX.BUILD} for
     * Minecraft {@code YEAR.DROP.HOTFIX}, leaving out a zero hotfix.
     *
     * @param version the NeoForge version, such as {@code 21.1.268} or {@code 26.3.0.117}
     * @return the Minecraft version, or empty for special builds such as April Fools snapshots
     */
    public static Optional<String> minecraftVersionOf(String version) {
        int[] parts = numericParts(version);
        if (parts.length < 3 || parts[0] < 20)
            return Optional.empty();

        if (parts[0] < 26)
            return Optional.of("1." + parts[0] + (parts[1] == 0 ? "" : "." + parts[1]));

        if (parts.length < 4)
            return Optional.empty();

        return Optional.of(parts[0] + "." + parts[1] + (parts[2] == 0 ? "" : "." + parts[2]));
    }

    /**
     * Reads the versions out of Maven metadata.
     *
     * @param metadata the contents of {@code maven-metadata.xml}
     * @return the versions, newest first
     */
    public static List<String> parse(String metadata) {
        Matcher matcher = VERSION_TAG.matcher(metadata);
        return matcher.results().map(result -> result.group(1).trim()).distinct().sorted(NEWEST_FIRST).toList();
    }

    private static List<String> download() {
        Request request = new Request.Builder().get().url(METADATA_URL).build();
        try (Response response = Railroad.HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful())
                throw new IOException("NeoForged Maven answered " + response.code());

            return parse(Objects.requireNonNull(response.body()).string());
        } catch (IOException exception) {
            throw new CompletionException(exception);
        }
    }

    private static int compareNumbers(String first, String second) {
        int[] firstParts = numericParts(first);
        int[] secondParts = numericParts(second);
        for (int index = 0; index < Math.max(firstParts.length, secondParts.length); index++) {
            int firstPart = index < firstParts.length ? firstParts[index] : 0;
            int secondPart = index < secondParts.length ? secondParts[index] : 0;
            if (firstPart != secondPart)
                return Integer.compare(secondPart, firstPart);
        }

        return Boolean.compare(isPrerelease(first), isPrerelease(second));
    }

    private static int[] numericParts(String version) {
        String numbers = version.split("-", 2)[0];
        try {
            return Arrays.stream(numbers.split("\\.")).mapToInt(Integer::parseInt).toArray();
        } catch (NumberFormatException exception) {
            return new int[0];
        }
    }
}

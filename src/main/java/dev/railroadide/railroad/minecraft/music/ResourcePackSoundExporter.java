package dev.railroadide.railroad.minecraft.music;

import dev.railroadide.railroad.AppResources;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Places an encoded song in a resource pack or mod resources folder as
 * {@code assets/<namespace>/sounds/<path>.ogg} and registers it in {@code assets/<namespace>/sounds.json}.
 */
public final class ResourcePackSoundExporter {
    /**
     * Characters allowed in a namespace.
     */
    public static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    /**
     * Characters allowed in a sound path.
     */
    public static final Pattern SOUND_PATH = Pattern.compile("[a-z0-9_.-]+(/[a-z0-9_.-]+)*");
    /**
     * The name of the credits file written beside songs that use recorded instruments.
     */
    public static final String CREDITS_FILE = "railroad_instrument_credits.txt";

    private ResourcePackSoundExporter() {
    }

    /**
     * Writes the sound and its sound event.
     *
     * @param root the resource pack or resources folder that contains {@code assets}
     * @param namespace the namespace, such as {@code mymod}
     * @param soundPath the path below {@code sounds}, without extension, such as {@code music/theme}
     * @param oggData the Ogg Vorbis file
     * @param subtitle the subtitle translation key, or an empty string for none
     * @return the written sound file
     * @throws IOException if writing fails or {@code sounds.json} cannot be read
     */
    public static Path export(Path root, String namespace, String soundPath, byte[] oggData, String subtitle)
        throws IOException {
        if (!NAMESPACE.matcher(namespace).matches())
            throw new IllegalArgumentException("Invalid namespace: " + namespace);

        if (!SOUND_PATH.matcher(soundPath).matches())
            throw new IllegalArgumentException("Invalid sound path: " + soundPath);

        Path assets = root.resolve("assets").resolve(namespace);
        Path soundFile = assets.resolve("sounds").resolve(soundPath + ".ogg");
        Files.createDirectories(soundFile.getParent());
        Files.write(soundFile, oggData);
        Path soundsJson = assets.resolve("sounds.json");
        String existing = Files.exists(soundsJson) ? Files.readString(soundsJson, StandardCharsets.UTF_8) : "";
        Files.writeString(soundsJson, mergeSoundEvent(existing, namespace, soundPath, subtitle),
            StandardCharsets.UTF_8);
        return soundFile;
    }

    /**
     * Writes the credits for Railroad's recorded instruments into the namespace's {@code sounds} folder, as their
     * license asks when music made with them is shared.
     *
     * @param root the resource pack or resources folder that contains {@code assets}
     * @param namespace the namespace the song was exported to
     * @return the written credits file
     * @throws IOException if writing fails
     */
    public static Path writeInstrumentCredits(Path root, String namespace) throws IOException {
        if (!NAMESPACE.matcher(namespace).matches())
            throw new IllegalArgumentException("Invalid namespace: " + namespace);

        Path credits = root.resolve("assets").resolve(namespace).resolve("sounds").resolve(CREDITS_FILE);
        try (InputStream stream = AppResources.getResourceAsStream("sounds/instruments/CREDITS.txt")) {
            if (stream == null)
                throw new IOException("Missing instrument credits");

            Files.createDirectories(credits.getParent());
            Files.write(credits, stream.readAllBytes());
        }

        return credits;
    }

    /**
     * Adds or replaces a sound event in the contents of a {@code sounds.json} file. Other events are kept.
     *
     * @param existing the current contents, or an empty string
     * @param namespace the namespace
     * @param soundPath the sound path, also used as the event name with slashes turned into dots
     * @param subtitle the subtitle translation key, or an empty string for none
     * @return the new contents
     * @throws IOException if the existing contents are not a JSON object
     */
    public static String mergeSoundEvent(String existing, String namespace, String soundPath, String subtitle)
        throws IOException {
        JsonObject root;
        try {
            root = existing.isBlank() ? new JsonObject() : JsonParser.parseString(existing).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException exception) {
            throw new IOException("sounds.json is not a JSON object", exception);
        }

        var sound = new JsonObject();
        sound.addProperty("name", namespace + ":" + soundPath);
        sound.addProperty("stream", true);
        JsonArray sounds = new JsonArray();
        sounds.add(sound);
        var event = new JsonObject();
        if (!subtitle.isBlank()) {
            event.addProperty("subtitle", subtitle);
        }

        event.add("sounds", sounds);
        root.add(eventName(soundPath), event);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    /**
     * Returns the sound event name for a sound path.
     *
     * @param soundPath the sound path
     * @return the event name, with slashes turned into dots
     */
    public static String eventName(String soundPath) {
        return soundPath.replace('/', '.');
    }
}

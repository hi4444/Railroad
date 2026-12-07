package dev.railroadide.railroad.minecraft.music;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Locale;
import java.util.List;

/**
 * Reads and writes music sequences as {@code .music.json} files. An empty file is read as a new song.
 */
public final class SequencerSongFormat {
    /**
     * The file name suffix of music sequences.
     */
    public static final String EXTENSION = "music.json";
    /**
     * The format version written to files.
     */
    public static final int VERSION = 2;

    private SequencerSongFormat() {
    }

    /**
     * Reads a song file.
     *
     * @param file the file
     * @return the song
     * @throws IOException if the file cannot be read or is not a music sequence
     */
    public static SequencerSong read(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /**
     * Parses a song.
     *
     * @param json the file contents
     * @return the song
     * @throws IOException if the text is not a music sequence
     */
    public static SequencerSong parse(String json) throws IOException {
        var song = new SequencerSong();
        if (json.isBlank())
            return song;

        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            int version = root.has("format") ? root.get("format").getAsInt() : VERSION;
            if (version > VERSION)
                throw new IOException("The song was saved by a newer version (format " + version + ")");

            song.setTitle(string(root, "title", ""));
            song.setBeatsPerMinute(root.has("bpm") ? root.get("bpm").getAsDouble() : 120);
            song.setBeatsPerBar(root.has("beatsPerBar") ? root.get("beatsPerBar").getAsInt() : 4);
            List<SequencerSong.Instrument> instruments = new ArrayList<>();
            for (JsonElement element : array(root, "instruments")) {
                instruments.add(readInstrument(element.getAsJsonObject()));
            }

            if (!instruments.isEmpty()) {
                song.setInstrument(0, instruments.getFirst());
                for (int index = 1; index < instruments.size(); index++) {
                    song.addInstrument(instruments.get(index));
                }
            }

            for (JsonElement element : array(root, "notes")) {
                JsonArray note = element.getAsJsonArray();
                int velocity = note.size() > 4 ? note.get(4).getAsInt() : 100;
                int bend = note.size() > 5 ? note.get(5).getAsInt() : 0;
                song.addNote(new SequencerSong.Note(note.get(0).getAsInt(), note.get(1).getAsInt(),
                    note.get(2).getAsInt(), note.get(3).getAsInt(), velocity, bend));
            }

            for (JsonElement element : array(root, "loops")) {
                JsonArray loop = element.getAsJsonArray();
                if (!song.addLoop(
                    new SequencerSong.Loop(loop.get(0).getAsInt(), loop.get(1).getAsInt(), loop.get(2).getAsInt())))
                    throw new IllegalArgumentException("Loop sections overlap");
            }
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException
            | IndexOutOfBoundsException | UnsupportedOperationException exception) {
            throw new IOException("Not a valid music sequence: " + exception.getMessage(), exception);
        }

        return song;
    }

    /**
     * Writes a song file.
     *
     * @param song the song
     * @param file the file
     * @throws IOException if the file cannot be written
     */
    public static void write(SequencerSong song, Path file) throws IOException {
        Files.writeString(file, toJson(song), StandardCharsets.UTF_8);
    }

    /**
     * Converts a song to the file format. Notes are written one per line, sorted by time.
     *
     * @param song the song
     * @return the file contents
     */
    public static String toJson(SequencerSong song) {
        var root = new JsonObject();
        root.addProperty("format", VERSION);
        root.addProperty("title", song.title());
        root.addProperty("bpm", song.beatsPerMinute());
        root.addProperty("beatsPerBar", song.beatsPerBar());
        JsonArray instruments = new JsonArray();
        for (SequencerSong.Instrument instrument : song.instruments()) {
            var object = new JsonObject();
            object.addProperty("name", instrument.name());
            if (instrument.isCustomSound()) {
                object.addProperty("sound", instrument.soundFile());
                object.addProperty("rootPitch", instrument.rootPitch());
            } else if (instrument.isSampled()) {
                object.addProperty("sampled", instrument.sampled().name().toLowerCase(Locale.ROOT));
            } else {
                object.addProperty("voice", instrument.voice().name().toLowerCase(Locale.ROOT));
            }

            object.addProperty("volume", instrument.volume());
            if (instrument.muted()) {
                object.addProperty("muted", true);
            }

            if (!instrument.effects().isNone()) {
                var effects = new JsonObject();
                effects.addProperty("echo", instrument.effects().echo());
                effects.addProperty("reverb", instrument.effects().reverb());
                effects.addProperty("brightness", instrument.effects().brightness());
                effects.addProperty("drive", instrument.effects().drive());
                object.add("effects", effects);
            }

            instruments.add(object);
        }

        root.add("instruments", instruments);
        if (!song.loops().isEmpty()) {
            JsonArray loops = new JsonArray();
            for (SequencerSong.Loop loop : song.loops()) {
                JsonArray entry = new JsonArray();
                entry.add(loop.start());
                entry.add(loop.end());
                entry.add(loop.times());
                loops.add(entry);
            }

            root.add("loops", loops);
        }

        root.add("notes", new JsonArray());
        String header = new GsonBuilder().setPrettyPrinting().create().toJson(root);
        var notes = new StringBuilder();
        List<SequencerSong.Note> sorted = new ArrayList<>(song.notes());
        sorted.sort(SequencerSong.NOTE_ORDER);
        for (int index = 0; index < sorted.size(); index++) {
            SequencerSong.Note note = sorted.get(index);
            notes.append(index == 0 ? "\n    " : ",\n    ").append('[').append(note.step()).append(", ")
                .append(note.length()).append(", ").append(note.pitch()).append(", ").append(note.instrument())
                .append(", ").append(note.velocity());
            if (note.bend() != 0) {
                notes.append(", ").append(note.bend());
            }

            notes.append(']');
        }

        if (!sorted.isEmpty()) {
            notes.append("\n  ");
        }

        return header.replace("\"notes\": []", "\"notes\": [" + notes + "]") + "\n";
    }

    private static SequencerSong.Instrument readInstrument(JsonObject object) {
        String name = string(object, "name", "Instrument");
        int volume = object.has("volume") ? object.get("volume").getAsInt() : 80;
        boolean muted = object.has("muted") && object.get("muted").getAsBoolean();
        SequencerSong.Effects effects = readEffects(
            object.has("effects") ? object.getAsJsonObject("effects") : new JsonObject());
        if (object.has("sound")) {
            int rootPitch = object.has("rootPitch") ? object.get("rootPitch").getAsInt() : 60;
            return new SequencerSong.Instrument(name, null, object.get("sound").getAsString(), rootPitch, volume, muted,
                effects);
        }

        if (object.has("sampled")) {
            var sampled = SampledInstrument.valueOf(object.get("sampled").getAsString().toUpperCase(Locale.ROOT));
            return new SequencerSong.Instrument(name, null, null, 60, volume, muted, effects, sampled);
        }

        var voice = SynthVoice.valueOf(string(object, "voice", "electric_piano").toUpperCase(Locale.ROOT));
        return new SequencerSong.Instrument(name, voice, null, 60, volume, muted, effects);
    }

    private static SequencerSong.Effects readEffects(JsonObject object) {
        SequencerSong.Effects none = SequencerSong.Effects.NONE;
        return new SequencerSong.Effects(integer(object, "echo", none.echo()), integer(object, "reverb", none.reverb()),
            integer(object, "brightness", none.brightness()), integer(object, "drive", none.drive()));
    }

    private static int integer(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : fallback;
    }

    private static JsonArray array(JsonObject object, String key) {
        return object.has(key) ? object.getAsJsonArray(key) : new JsonArray();
    }
}

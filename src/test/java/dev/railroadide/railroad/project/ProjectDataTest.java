package dev.railroadide.railroad.project;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers reading typed values from project data.
 */
public class ProjectDataTest {
    /**
     * Stored booleans and numbers are returned instead of the fallback, and a value of another type falls back.
     */
    @Test
    public void primitiveValuesAreRead() {
        var data = new ProjectData();
        data.set("mixins", true);
        data.set("count", 3);
        data.set("ratio", 0.5);
        data.set("name", "text");
        assertTrue(data.getAsBoolean("mixins", false));
        assertEquals(3, data.getAsInt("count", 0));
        assertEquals(0.5, data.getAsDouble("ratio", 0));
        assertFalse(data.getAsBoolean("name", false));
        assertFalse(data.getAsBoolean("missing", false));
    }
}

package dev.railroadide.railroad.utility;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers how run configurations turn environment variables into text and back.
 */
public class StringUtilsTest {
    /**
     * Values holding semicolons, equals signs and backslashes come back unchanged and in order.
     */
    @Test
    public void environmentVariablesSurviveTheRoundTrip() {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("PATH", "C:\\Tools\\bin;D:\\Java\\bin\\");
        variables.put("JAVA_OPTS", "-Dkey=value -Dother=a=b");
        variables.put("EMPTY", "");

        String text = StringUtils.environmentVariablesToString(variables);

        assertTrue(StringUtils.isValidEnvironmentVariablesString(text));
        assertEquals(variables, StringUtils.stringToEnvironmentVariables(text));
        assertEquals(List.copyOf(variables.keySet()),
            List.copyOf(StringUtils.stringToEnvironmentVariables(text).keySet()));
    }

    /**
     * Typed text keeps plain Windows paths as they are, and only a backslash before a semicolon joins two parts.
     */
    @Test
    public void typedTextKeepsPlainBackslashes() {
        assertEquals(Map.of("HOME", "C:\\Users\\me", "MODE", "dev"),
            StringUtils.stringToEnvironmentVariables("HOME=C:\\Users\\me;MODE=dev"));
        assertEquals(Map.of("PATH", "a;b"), StringUtils.stringToEnvironmentVariables("PATH=a\\;b"));
    }

    /**
     * A part without a name or an equals sign is rejected.
     */
    @Test
    public void malformedTextIsRejected() {
        assertFalse(StringUtils.isValidEnvironmentVariablesString("=value"));
        assertFalse(StringUtils.isValidEnvironmentVariablesString("KEY"));
        assertTrue(StringUtils.isValidEnvironmentVariablesString(""));
    }
}

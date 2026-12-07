package dev.railroadide.railroad.project.onboarding.creation;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the text of an official starter project (the Fabric example mod or a Forge or NeoForge MDK) into the user's
 * mod. Every starter uses the same placeholder names, so renaming them everywhere keeps the code, the build files and
 * the mod metadata pointing at each other.
 *
 * @param oldPackage the starter's base package, such as {@code com.example} or {@code com.example.examplemod}
 * @param newPackage the user's base package
 * @param newMainClass the name of the user's main class, replacing {@code ExampleMod}
 * @param newModId the user's mod id, replacing {@code modid} and {@code examplemod}
 * @param newModName the user's mod name, replacing {@code Example Mod}
 */
public record StarterProjectRewriter(
    String oldPackage,
    String newPackage,
    String newMainClass,
    String newModId,
    String newModName
) {
    /**
     * The name of the starter's main class.
     */
    public static final String EXAMPLE_MAIN_CLASS = "ExampleMod";

    private static final Pattern MAIN_CLASS = Pattern.compile("\\b" + EXAMPLE_MAIN_CLASS + "(\\w*)\\b");
    private static final Pattern MOD_ID = Pattern.compile("\\b(?:examplemod|modid)\\b(?!\\s*=)");
    private static final Pattern MOD_NAME = Pattern.compile("\\bExample Mod\\b");
    private static final Pattern FABRIC_YARN_MAPPINGS = Pattern.compile(
        "(?m)^(\\s*)mappings\\s+\"net\\.fabricmc:yarn:[^\"]*\"\\s*$");
    private static final Pattern SPLIT_SOURCES = Pattern.compile("(?m)^\\s*splitEnvironmentSourceSets\\(\\)\\s*\\R");
    private static final Pattern CLIENT_SOURCE_SET = Pattern
        .compile("(?m)^\\s*sourceSet\\s+sourceSets\\.client\\s*\\R");
    private static final Pattern PARCHMENT_BLOCK = Pattern.compile("(?m)^\\s*parchment\\s*\\{[^}]*}\\s*\\R");
    private static final Pattern FORGE_DEPENDENCY = Pattern.compile("(net\\.minecraftforge:forge:)[^'\"]+");
    private static final Pattern FORGE_MAPPINGS = Pattern.compile(
        "(mappings\\s+channel:\\s*)['\"][^'\"]*['\"](\\s*,\\s*version:\\s*)['\"][^'\"]*['\"]");
    private static final Pattern COMMENTED_ACCESS_TRANSFORMER = Pattern.compile(
        "(?m)^(\\s*)//\\s*(accessTransformer\\s*=.*)$");
    private static final Pattern LOOM_BLOCK = Pattern.compile("(?m)^loom\\s*\\{\\s*$");
    private static final Pattern TOML_DESCRIPTION = Pattern.compile("description\\s*=\\s*'''[\\s\\S]*?'''");

    /**
     * Validates the names.
     *
     * @param oldPackage the starter's base package
     * @param newPackage the user's base package
     * @param newMainClass the user's main class name
     * @param newModId the user's mod id
     * @param newModName the user's mod name
     */
    public StarterProjectRewriter {
        Objects.requireNonNull(oldPackage, "oldPackage");
        Objects.requireNonNull(newPackage, "newPackage");
        Objects.requireNonNull(newMainClass, "newMainClass");
        Objects.requireNonNull(newModId, "newModId");
        Objects.requireNonNull(newModName, "newModName");
    }

    /**
     * Replaces the starter's package, class names, mod id and mod name in a file's text.
     *
     * @param text the file contents
     * @return the rewritten contents
     */
    public String rewrite(String text) {
        String packageRenamed = Pattern
            .compile("(?<![\\w.])" + Pattern.quote(oldPackage) + "(?![\\w])")
            .matcher(text)
            .replaceAll(Matcher.quoteReplacement(newPackage));
        String classesRenamed = MAIN_CLASS.matcher(packageRenamed)
            .replaceAll(match -> Matcher.quoteReplacement(newMainClass + match.group(1)));
        String modIdRenamed = MOD_ID.matcher(classesRenamed).replaceAll(Matcher.quoteReplacement(newModId));
        return MOD_NAME.matcher(modIdRenamed).replaceAll(Matcher.quoteReplacement(newModName));
    }

    /**
     * Renames a file or folder name that carries the starter's class name or mod id.
     *
     * @param fileName the file or folder name
     * @return the new name, or the same name when nothing applies
     */
    public String rewriteFileName(String fileName) {
        String classesRenamed = MAIN_CLASS.matcher(fileName)
            .replaceAll(match -> Matcher.quoteReplacement(newMainClass + match.group(1)));
        return MOD_ID.matcher(classesRenamed).replaceAll(Matcher.quoteReplacement(newModId));
    }

    /**
     * Sets a key in the text of a {@code .properties} file, but only when the starter already has that key, so that
     * keys from other loader versions are never added.
     *
     * @param properties the file contents
     * @param key the key
     * @param value the new value
     * @return the changed contents
     */
    public static String setExistingProperty(String properties, String key, String value) {
        return Pattern.compile("(?m)^" + Pattern.quote(key) + "\\s*=.*$")
            .matcher(properties)
            .replaceAll(Matcher.quoteReplacement(key + "=" + value));
    }

    /**
     * Sets a top-level {@code name = 'value'} assignment in a Gradle build script when the starter sets it as a
     * plain string.
     *
     * @param buildScript the build script
     * @param name the assigned property, such as {@code group}
     * @param value the new value
     * @return the changed build script
     */
    public static String setStringAssignment(String buildScript, String name, String value) {
        return Pattern.compile("(?m)^(" + Pattern.quote(name) + "\\s*=\\s*)(['\"])[^'\"]*\\2\\s*$")
            .matcher(buildScript)
            .replaceAll(match -> Matcher.quoteReplacement(match.group(1) + "'" + value + "'"));
    }

    /**
     * Swaps Fabric's Yarn mappings for Mojang's official mappings, optionally layered with Parchment. Builds that
     * declare no mappings, such as unobfuscated Minecraft versions, are left alone.
     *
     * @param buildScript the build script
     * @param parchment the Parchment version to layer on top, or null for plain official mappings
     * @return the changed build script
     */
    public static String useOfficialFabricMappings(String buildScript, String parchment) {
        Matcher matcher = FABRIC_YARN_MAPPINGS.matcher(buildScript);
        if (!matcher.find())
            return buildScript;

        String indent = matcher.group(1);
        String replacement = parchment == null
            ? indent + "mappings loom.officialMojangMappings()"
            : indent + "mappings loom.layered() {\n" + indent + "\tofficialMojangMappings()\n" + indent
                + "\tparchment(\"org.parchmentmc.data:parchment-${project.minecraft_version}:" + parchment
                + "@zip\")\n" + indent + "}";
        String changed = matcher.replaceFirst(Matcher.quoteReplacement(replacement));
        if (parchment == null || changed.contains("maven.parchmentmc.org"))
            return changed;

        return changed.replaceFirst("(?m)^repositories\\s*\\{\\s*$",
            Matcher.quoteReplacement("repositories {\n\tmaven { url = 'https://maven.parchmentmc.org' }"));
    }

    /**
     * Removes Fabric's separate client source set from a build script.
     *
     * @param buildScript the build script
     * @return the changed build script
     */
    public static String removeFabricSplitSources(String buildScript) {
        return CLIENT_SOURCE_SET.matcher(SPLIT_SOURCES.matcher(buildScript).replaceAll("")).replaceAll("");
    }

    /**
     * Points Fabric Loom at an access widener file.
     *
     * @param buildScript the build script
     * @param resourcePath the access widener path inside {@code src/main/resources}
     * @return the changed build script
     */
    public static String addFabricAccessWidener(String buildScript, String resourcePath) {
        if (buildScript.contains("accessWidenerPath"))
            return buildScript;

        String line = "\taccessWidenerPath = file(\"src/main/resources/" + resourcePath + "\")";
        Matcher matcher = LOOM_BLOCK.matcher(buildScript);
        if (matcher.find())
            return buildScript.substring(0, matcher.end()) + "\n" + line + buildScript.substring(matcher.end());

        return buildScript + "\nloom {\n" + line + "\n}\n";
    }

    /**
     * Removes the Parchment block from a NeoForge ModDevGradle build script, leaving Mojang's official names.
     *
     * @param buildScript the build script
     * @return the changed build script
     */
    public static String removeNeoforgeParchment(String buildScript) {
        return PARCHMENT_BLOCK.matcher(buildScript).replaceAll("");
    }

    /**
     * Sets the Forge version in a build script that names it directly, as ForgeGradle 7 starters do.
     *
     * @param buildScript the build script
     * @param forgeVersion the full Forge version, such as {@code 1.21.1-52.1.21}
     * @return the changed build script
     */
    public static String setForgeDependency(String buildScript, String forgeVersion) {
        return FORGE_DEPENDENCY.matcher(buildScript).replaceAll(match -> Matcher.quoteReplacement(match.group(1)
            + forgeVersion));
    }

    /**
     * Sets the mappings in a build script that names them directly, as ForgeGradle 7 starters do.
     *
     * @param buildScript the build script
     * @param channel the mappings channel, such as {@code official}
     * @param version the mappings version
     * @return the changed build script
     */
    public static String setForgeMappings(String buildScript, String channel, String version) {
        return FORGE_MAPPINGS.matcher(buildScript).replaceAll(match -> Matcher.quoteReplacement(match.group(1) + "'"
            + channel + "'" + match.group(2) + "'" + version + "'"));
    }

    /**
     * Turns on a commented-out {@code accessTransformer} line in a Forge build script.
     *
     * @param buildScript the build script
     * @return the changed build script
     */
    public static String enableForgeAccessTransformer(String buildScript) {
        return COMMENTED_ACCESS_TRANSFORMER.matcher(buildScript).replaceFirst("$1$2");
    }

    /**
     * Sets a quoted top-level value in a {@code mods.toml} file when the starter writes it out literally. Values that
     * Gradle fills in from {@code gradle.properties} are left for the properties file.
     *
     * @param toml the file contents
     * @param key the key, such as {@code license}
     * @param value the new value
     * @return the changed contents
     */
    public static String setTomlString(String toml, String key, String value) {
        return Pattern.compile("(?m)^(" + Pattern.quote(key) + "\\s*=\\s*)\"(?![^\"]*\\$\\{)[^\"]*\"")
            .matcher(toml)
            .replaceAll(match -> Matcher.quoteReplacement(match.group(1) + "\"" + escapeToml(value) + "\""));
    }

    /**
     * Replaces the multi-line description in a {@code mods.toml} file.
     *
     * @param toml the file contents
     * @param description the new description
     * @return the changed contents
     */
    public static String setTomlDescription(String toml, String description) {
        return TOML_DESCRIPTION.matcher(toml)
            .replaceFirst(Matcher.quoteReplacement("description='''" + description.replace("'''", "") + "'''"));
    }

    private static String escapeToml(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

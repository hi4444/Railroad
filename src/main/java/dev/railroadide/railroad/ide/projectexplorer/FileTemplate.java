package dev.railroadide.railroad.ide.projectexplorer;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;

/**
 * Something the creation dialog can make: a file with starting content, a folder or a Java package.
 */
public enum FileTemplate {
    /**
     * A file named exactly as typed, with no content.
     */
    EMPTY_FILE(Kind.FILE, "empty_file", "", "", FontAwesomeSolid.FILE, ""),
    /**
     * A plain text file.
     */
    TEXT(Kind.FILE, "text", "txt", "", FontAwesomeSolid.FILE_ALT, ""),
    /**
     * A Markdown document headed with its name.
     */
    MARKDOWN(Kind.FILE, "markdown", "md", "", FontAwesomeSolid.FILE_ALT, "# ${name}\n"),
    /**
     * A JSON object.
     */
    JSON(Kind.FILE, "json", "json", "", FontAwesomeSolid.FILE_CODE, "{\n}\n"),
    /**
     * A Java properties file.
     */
    PROPERTIES(Kind.FILE, "properties", "properties", "", FontAwesomeSolid.SLIDERS_H, ""),
    /**
     * A YAML document.
     */
    YAML(Kind.FILE, "yaml", "yml", "", FontAwesomeSolid.FILE_CODE, ""),
    /**
     * A TOML document.
     */
    TOML(Kind.FILE, "toml", "toml", "", FontAwesomeSolid.FILE_CODE, ""),
    /**
     * An empty song for the music sequencer.
     */
    MUSIC_SEQUENCE(Kind.FILE, "music_sequence", "music.json", "", FontAwesomeSolid.MUSIC, ""),
    /**
     * A folder; slashes in the name make nested folders.
     */
    FOLDER(Kind.FOLDER, "folder", "", "", FontAwesomeSolid.FOLDER, ""),
    /**
     * A Java package; dots in the name make nested folders.
     */
    PACKAGE(Kind.PACKAGE, "package", "", "", FontAwesomeSolid.BOX, ""),
    /**
     * A Java class.
     */
    JAVA_CLASS(Kind.JAVA, "java_class", "java", "", FontAwesomeSolid.CUBE, "public class ${name} {\n}\n"),
    /**
     * A Java interface.
     */
    JAVA_INTERFACE(Kind.JAVA, "java_interface", "java", "", FontAwesomeSolid.CUBE, "public interface ${name} {\n}\n"),
    /**
     * A Java enum.
     */
    JAVA_ENUM(Kind.JAVA, "java_enum", "java", "", FontAwesomeSolid.LIST_OL, "public enum ${name} {\n}\n"),
    /**
     * A Java record.
     */
    JAVA_RECORD(Kind.JAVA, "java_record", "java", "", FontAwesomeSolid.CUBE, "public record ${name}() {\n}\n"),
    /**
     * A Java annotation type.
     */
    JAVA_ANNOTATION(Kind.JAVA, "java_annotation", "java", "", FontAwesomeSolid.AT, "public @interface ${name} {\n}\n"),
    /**
     * A Java exception class.
     */
    JAVA_EXCEPTION(Kind.JAVA, "java_exception", "java", "", FontAwesomeSolid.EXCLAMATION_TRIANGLE, """
        public class ${name} extends RuntimeException {
            public ${name}(String message) {
                super(message);
            }
        }
        """),
    /**
     * A Minecraft item model that uses a flat item texture of the same name.
     */
    ITEM_MODEL(Kind.MINECRAFT, "item_model", "json", "", FontAwesomeSolid.GEM, """
        {
          "parent": "minecraft:item/generated",
          "textures": {
            "layer0": "${namespace}:item/${name}"
          }
        }
        """),
    /**
     * A Minecraft block model with one texture of the same name on every side.
     */
    BLOCK_MODEL(Kind.MINECRAFT, "block_model", "json", "", FontAwesomeSolid.CUBES, """
        {
          "parent": "minecraft:block/cube_all",
          "textures": {
            "all": "${namespace}:block/${name}"
          }
        }
        """),
    /**
     * A Minecraft blockstate that always shows the block model of the same name.
     */
    BLOCKSTATE(Kind.MINECRAFT, "blockstate", "json", "", FontAwesomeSolid.CUBES, """
        {
          "variants": {
            "": {
              "model": "${namespace}:block/${name}"
            }
          }
        }
        """),
    /**
     * A Minecraft shaped crafting recipe that makes the item of the same name.
     */
    SHAPED_RECIPE(Kind.MINECRAFT, "shaped_recipe", "json", "", FontAwesomeSolid.TH, """
        {
          "type": "minecraft:crafting_shaped",
          "pattern": [
            "###",
            "# #",
            "###"
          ],
          "key": {
            "#": "minecraft:stick"
          },
          "result": {
            "id": "${namespace}:${name}",
            "count": 1
          }
        }
        """),
    /**
     * A Minecraft shapeless crafting recipe that makes the item of the same name.
     */
    SHAPELESS_RECIPE(Kind.MINECRAFT, "shapeless_recipe", "json", "", FontAwesomeSolid.TH, """
        {
          "type": "minecraft:crafting_shapeless",
          "ingredients": [
            "minecraft:stick"
          ],
          "result": {
            "id": "${namespace}:${name}",
            "count": 1
          }
        }
        """),
    /**
     * A Minecraft loot table that drops the block of the same name.
     */
    BLOCK_LOOT_TABLE(Kind.MINECRAFT, "block_loot_table", "json", "", FontAwesomeSolid.BOX_OPEN, """
        {
          "type": "minecraft:block",
          "pools": [
            {
              "rolls": 1,
              "entries": [
                {
                  "type": "minecraft:item",
                  "name": "${namespace}:${name}"
                }
              ],
              "conditions": [
                {
                  "condition": "minecraft:survives_explosion"
                }
              ]
            }
          ]
        }
        """),
    /**
     * A Minecraft tag with no values.
     */
    TAG(Kind.MINECRAFT, "tag", "json", "", FontAwesomeSolid.TAG, """
        {
          "replace": false,
          "values": []
        }
        """),
    /**
     * A Minecraft language file.
     */
    LANGUAGE(Kind.MINECRAFT, "language", "json", "en_us", FontAwesomeSolid.LANGUAGE, """
        {
          "item.${namespace}.example": "Example"
        }
        """),
    /**
     * A resource or data pack description.
     */
    PACK_MCMETA(Kind.MINECRAFT, "pack_mcmeta", "mcmeta", "pack", FontAwesomeSolid.INFO_CIRCLE, """
        {
          "pack": {
            "pack_format": 34,
            "description": "${namespace} resources"
          }
        }
        """);

    private final Kind kind;
    private final String key;
    private final String extension;
    private final String suggestedName;
    private final Ikon icon;
    private final String content;

    FileTemplate(Kind kind, String key, String extension, String suggestedName, Ikon icon, String content) {
        this.kind = kind;
        this.key = key;
        this.extension = extension;
        this.suggestedName = suggestedName;
        this.icon = icon;
        this.content = content;
    }

    /**
     * Returns what this template creates.
     *
     * @return the kind of entry
     */
    public Kind kind() {
        return kind;
    }

    /**
     * Returns the translation key of this template's display name.
     *
     * @return the translation key
     */
    public String labelKey() {
        return "railroad.file_template." + key;
    }

    /**
     * Returns the extension added to the typed name when it does not already end with it.
     *
     * @return the extension without a leading dot, or an empty string for none
     */
    public String extension() {
        return extension;
    }

    /**
     * Returns the name the dialog starts with.
     *
     * @return the suggested name, or an empty string for none
     */
    public String suggestedName() {
        return suggestedName;
    }

    /**
     * Returns the icon shown next to this template.
     *
     * @return the icon
     */
    public Ikon icon() {
        return icon;
    }

    /**
     * Returns the starting content, with {@code ${name}} and {@code ${namespace}} placeholders.
     *
     * @return the content template
     */
    public String content() {
        return content;
    }

    /**
     * What a template creates and how its name is checked.
     */
    public enum Kind {
        /**
         * A file whose name may include folders separated by slashes.
         */
        FILE,
        /**
         * A folder whose name may include nested folders separated by slashes.
         */
        FOLDER,
        /**
         * A Java package whose dotted name becomes nested folders.
         */
        PACKAGE,
        /**
         * A Java source file whose dotted name may include sub-packages.
         */
        JAVA,
        /**
         * A Minecraft resource whose name must be a valid resource location path.
         */
        MINECRAFT
    }
}

package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.project.ProjectContext;
import dev.railroadide.railroad.project.ProjectData;
import dev.railroadide.railroad.project.ProjectType;
import dev.railroadide.railroad.project.ProjectTypeRegistry;
import dev.railroadide.railroad.project.creation.CreationStep;
import dev.railroadide.railroad.project.creation.ProgressReporter;
import dev.railroadide.railroad.project.creation.service.ChecksumService;
import dev.railroadide.railroad.project.creation.service.FilesService;
import dev.railroadide.railroad.project.creation.service.HttpService;
import dev.railroadide.railroad.project.creation.service.ZipService;
import dev.railroadide.railroad.project.onboarding.keys.ForgeProjectKeys;
import dev.railroadide.railroad.project.onboarding.keys.MinecraftProjectKeys;
import dev.railroadide.railroad.switchboard.pojo.MinecraftVersion;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * Downloads the official starter project for the chosen loader and Minecraft version and unpacks it into the project
 * folder: the Fabric example mod, the Forge MDK, or the NeoForge ModDevGradle MDK. Using the loaders' own starters
 * keeps
 * the build files right for every version, since each loader updates them alongside its releases.
 *
 * @param http service used to download the starter
 * @param files service used to move the unpacked files and remove the archive
 * @param zip service used to unpack the starter
 * @param checksum service used to verify the Forge MDK
 */
public record DownloadStarterProjectStep(
    HttpService http,
    FilesService files,
    ZipService zip,
    ChecksumService checksum
) implements CreationStep {
    private static final String ARCHIVE_NAME = "starter-project.zip";
    private static final String UNPACK_FOLDER = "starter-project";

    @Override
    public String id() {
        return "railroad:download_starter_project";
    }

    @Override
    public String translationKey() {
        return "railroad.project.creation.task.download_starter_project";
    }

    @Override
    public void run(ProjectContext ctx, ProgressReporter reporter) throws Exception {
        ProjectType type = ctx.data().get(ProjectData.DefaultKeys.TYPE, ProjectType.class);
        MinecraftVersion minecraftVersion = ctx.data().get(MinecraftProjectKeys.MINECRAFT_VERSION,
            MinecraftVersion.class);
        if (type == null || minecraftVersion == null)
            throw new IllegalStateException("The project type and Minecraft version must be chosen first");

        Path projectDir = ctx.projectDir();
        Path archive = projectDir.resolve(ARCHIVE_NAME);
        URI source = starterUri(type, minecraftVersion.id(),
            ctx.data().getAsString(ForgeProjectKeys.FORGE_VERSION, null));
        reporter.info("Downloading the starter project from " + source + "...");
        http.download(source, archive);
        if (type.equals(ProjectTypeRegistry.FORGE)) {
            verifyForgeChecksum(source, archive, reporter);
        }

        reporter.info("Unpacking the starter project...");
        Path unpacked = projectDir.resolve(UNPACK_FOLDER);
        zip.unzip(archive, unpacked);
        files.delete(archive);
        Path root = singleFolderInside(unpacked);
        files.extractDirectoryContents(root, projectDir, StandardCopyOption.REPLACE_EXISTING);
        files.deleteDirectory(unpacked);
    }

    /**
     * Works out where a loader's starter project is published.
     *
     * @param type the loader
     * @param minecraftVersionId the Minecraft version
     * @param forgeVersion the full Forge or NeoForge version, used by Forge
     * @return the address of the starter archive
     * @throws Exception if checking which Fabric branches exist fails
     */
    public URI starterUri(ProjectType type, String minecraftVersionId, String forgeVersion) throws Exception {
        if (type.equals(ProjectTypeRegistry.FABRIC))
            return fabricUri(minecraftVersionId);

        if (type.equals(ProjectTypeRegistry.FORGE)) {
            if (forgeVersion == null)
                throw new IllegalStateException("The Forge version must be chosen first");

            return URI.create("https://maven.minecraftforge.net/net/minecraftforge/forge/" + forgeVersion + "/forge-"
                + forgeVersion + "-mdk.zip");
        }

        if (type.equals(ProjectTypeRegistry.NEOFORGE)) {
            URI uri = URI.create("https://github.com/NeoForgeMDKs/MDK-" + minecraftVersionId
                + "-ModDevGradle/archive/refs/heads/main.zip");
            if (http.isNotFound(uri))
                throw new IllegalStateException("NeoForge has no starter project for Minecraft " + minecraftVersionId);

            return uri;
        }

        throw new IllegalStateException("Unsupported project type: " + type.getName());
    }

    private URI fabricUri(String minecraftVersionId) throws Exception {
        for (String branch : fabricBranches(minecraftVersionId)) {
            URI uri = URI.create("https://github.com/FabricMC/fabric-example-mod/archive/refs/heads/" + branch
                + ".zip");
            if (!http.isNotFound(uri))
                return uri;
        }

        throw new IllegalStateException("Fabric has no example mod for Minecraft " + minecraftVersionId);
    }

    /**
     * Lists the Fabric example mod branches to try for a Minecraft version, the exact version first and then its
     * major release, since the example mod only has branches for some versions.
     *
     * @param minecraftVersionId the Minecraft version
     * @return the branch names to try in order
     */
    public static List<String> fabricBranches(String minecraftVersionId) {
        String release = minecraftVersionId.split("[-_ ]", 2)[0];
        String major = release.replaceFirst("^(\\d+\\.\\d+)\\.\\d+$", "$1");
        return Stream.of(minecraftVersionId, release, major).distinct().toList();
    }

    private void verifyForgeChecksum(URI source, Path archive, ProgressReporter reporter) throws Exception {
        reporter.info("Verifying the Forge MDK checksum...");
        Path checksumFile = archive.resolveSibling(ARCHIVE_NAME + ".sha256");
        http.download(URI.create(source + ".sha256"), checksumFile);
        String expected = files.readString(checksumFile).trim();
        files.delete(checksumFile);
        if (!checksum.verify(archive, "SHA-256", expected)) {
            files.delete(archive);
            throw new IllegalStateException("The downloaded Forge MDK does not match its checksum");
        }
    }

    private static Path singleFolderInside(Path folder) throws Exception {
        try (Stream<Path> children = Files.list(folder)) {
            List<Path> entries = children.toList();
            return entries.size() == 1 && Files.isDirectory(entries.getFirst()) ? entries.getFirst() : folder;
        }
    }
}

package dev.railroadide.railroad.project.onboarding.creation;

import dev.railroadide.railroad.project.ProjectCreationPipeline;
import dev.railroadide.railroad.project.ProjectType;
import dev.railroadide.railroad.project.ProjectTypeRegistry;
import dev.railroadide.railroad.project.creation.CreationStepProvider;
import dev.railroadide.railroad.project.creation.CreationStepRegistry;
import dev.railroadide.railroad.project.creation.ProjectCreationPipelineService;
import dev.railroadide.railroad.project.creation.ProjectServiceRegistry;
import dev.railroadide.railroad.project.creation.service.*;
import dev.railroadide.railroad.project.onboarding.creation.step.*;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds creation pipelines for Fabric, Forge, and NeoForge projects from each loader's official starter project,
 * then lets registered providers customize their steps. Providers run in registration order after the default steps are
 * added.
 */
public final class DefaultProjectCreationPipelineService implements ProjectCreationPipelineService {
    private final List<CreationStepProvider> providers = new ArrayList<>();

    @Override
    public ProjectCreationPipeline createProject(@NotNull ProjectType type, @NotNull ProjectServiceRegistry services) {
        var registry = new CreationStepRegistry();
        registerDefaultProviders(registry, type, services);

        for (CreationStepProvider provider : this.providers) {
            if (provider.supports(type)) {
                provider.provideSteps(services, registry);
            }
        }

        return new ProjectCreationPipeline(registry.getSteps());
    }

    @Override
    public void addProvider(@NotNull CreationStepProvider provider) {
        this.providers.add(provider);
    }

    @Override
    public void registerDefaultProviders(
        @NotNull CreationStepRegistry registry,
        @NotNull ProjectType type,
        @NotNull ProjectServiceRegistry services
    ) {
        FilesService files = services.get(FilesService.class);
        var download = new DownloadStarterProjectStep(services.get(HttpService.class), files,
            services.get(ZipService.class), services.get(ChecksumService.class));
        if (type.equals(ProjectTypeRegistry.FABRIC)) {
            registry.addAll(
                new CreateDirectoriesStep(files),
                download,
                new CustomizeStarterProjectStep(files),
                new UpdateFabricModJsonStep(files),
                new RunGenSourcesStep(services.get(GradleService.class)),
                new InitGitStep(services.get(GitService.class)));
        } else if (type.equals(ProjectTypeRegistry.FORGE) || type.equals(ProjectTypeRegistry.NEOFORGE)) {
            registry.addAll(
                new CreateDirectoriesStep(files),
                download,
                new CustomizeStarterProjectStep(files),
                new CreateAccessTransformerStep(files),
                new CreateMixinsJsonStep(files),
                new UpdateForgeModsTomlStep(files),
                new InitGitStep(services.get(GitService.class)));
        }
    }
}

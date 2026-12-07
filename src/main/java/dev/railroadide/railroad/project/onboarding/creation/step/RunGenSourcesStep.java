package dev.railroadide.railroad.project.onboarding.creation.step;

import dev.railroadide.railroad.Railroad;
import dev.railroadide.railroad.project.ProjectContext;
import dev.railroadide.railroad.project.creation.CreationStep;
import dev.railroadide.railroad.project.creation.ProgressReporter;
import dev.railroadide.railroad.project.creation.service.GradleService;

/**
 * Runs the new project's {@code genSources} Gradle task to prepare Minecraft sources. The project is complete without
 * them, so a failure is reported and creation carries on; the task can be run again later from the Gradle panel.
 *
 * @param gradle service used to execute the task in the project directory
 */
public record RunGenSourcesStep(GradleService gradle) implements CreationStep {
    @Override
    public String id() {
        return "railroad:run_gen_sources";
    }

    @Override
    public String translationKey() {
        return "railroad.project.creation.task.running_gen_sources";
    }

    @Override
    public void run(ProjectContext ctx, ProgressReporter reporter) throws Exception {
        reporter.info("Running gradlew genSources...");
        try {
            gradle.runTasks(ctx.projectDir(), "genSources");
        } catch (Exception exception) {
            Railroad.LOGGER.warn("genSources failed for {}", ctx.projectDir(), exception);
            reporter.info("Could not generate Minecraft sources (" + exception.getMessage()
                + "). The project was still created; run genSources from the Gradle panel later.");
        }
    }
}

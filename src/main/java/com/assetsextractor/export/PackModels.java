package com.assetsextractor.export;

import com.assetsextractor.Extractor;
import com.assetsextractor.core.EditedModel;
import com.assetsextractor.core.GeoImport;
import com.assetsextractor.core.JsonParser;
import com.assetsextractor.core.LLibraryPatcher;
import com.assetsextractor.core.LLibraryReader;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Models from resource packs. A pack puts the geometry file that Blockbench exported (File > Export > Export Bedrock Geometry) at
 * {@code assets/<namespace>/assets_extractor/entity/<entity id>.geo.json}. The first time a mob is drawn after a resource reload, the shapes of
 * the parts of its model are replaced by that file. The parts, their pivots and the animation code of the mod stay untouched.
 */
public final class PackModels {
	private static final String SUFFIX = ".geo.json";

	/** The models that were handled already (weak, so a model of an old renderer does not stay in memory after a reload) */
	private static final Map<Object, Boolean> DONE = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<String, Optional<Source>> SOURCES = new ConcurrentHashMap<>();
	private static final Map<String, List<String>> REPORTS = new ConcurrentHashMap<>();

	private PackModels() {}

	private record Source(String path, EditedModel.Result project) {}

	/** What {@code /assetsextractor check} shows about one entity type */
	public record Status(boolean fileFound, String expectedPath, List<String> lines) {}

	/** Called when the resources are reloaded: the files of the packs may have changed */
	public static void clear() {
		SOURCES.clear();
		REPORTS.clear();
		DONE.clear();
	}

	public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
		final Object model = event.getRenderer().getModel();

		if (DONE.put(model, Boolean.TRUE) != null)
			return;

		apply(BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()), model);
	}

	public static Status status(ResourceLocation id) {
		final Optional<Source> source = source(id);
		final String expected = "assets/" + id.getNamespace() + "/" + path(id, SUFFIX);

		if (source.isEmpty())
			return new Status(false, expected, List.of());

		return new Status(true, expected, REPORTS.getOrDefault(id.toString(), List.of()));
	}

	private static String path(ResourceLocation id, String suffix) {
		return Extractor.PACK + "/entity/" + id.getPath() + suffix;
	}

	private static Optional<Source> source(ResourceLocation id) {
		return SOURCES.computeIfAbsent(id.toString(), key -> load(id));
	}

	private static Optional<Source> load(ResourceLocation id) {
		final ResourceLocation location = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path(id, SUFFIX));
		final Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);

		if (resource.isEmpty())
			return Optional.empty();

		try (InputStream in = resource.get().open()) {
			final Object parsed = JsonParser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));

			if (parsed instanceof Map<?, ?> map) {
				@SuppressWarnings("unchecked")
				final Map<String, Object> document = (Map<String, Object>) map;

				return Optional.of(new Source(location.toString(), GeoImport.read(document)));
			}
		}
		catch (IOException | RuntimeException ex) {
			Extractor.LOGGER.error("The model file {} could not be read", location, ex);
			REPORTS.put(id.toString(), List.of("The model file " + location + " could not be read: " + ex));
		}

		return Optional.empty();
	}

	private static void apply(ResourceLocation id, Object model) {
		final Optional<Source> source = source(id);

		if (source.isEmpty())
			return;

		final List<String> lines = new ArrayList<>();

		REPORTS.put(id.toString(), lines);
		lines.add("Pack model: " + source.get().path());

		if (!LLibraryReader.supports(model)) {
			lines.add("The model class " + model.getClass().getName() + " is not a LLibrary model: not applied (this version replaces models built with LLibrary)");
			Extractor.LOGGER.warn("Pack model for {} found, but {} is not a LLibrary model", id, model.getClass().getName());

			return;
		}

		try {
			final LLibraryReader.Result read = LLibraryReader.read(model, RenderProbe.create(model));
			final EditedModel.Result project = source.get().project();
			final LLibraryPatcher.Report report = LLibraryPatcher.apply(model, read, project);

			if (report.applied)
				lines.add("Applied: " + report.partsPatched + " parts, " + report.cubesWritten + " cubes written (the file has " + project.groups.size() + " bones, " + project.cubeCount + " cubes)");
			else
				lines.add("NOT applied");

			if (project.textureWidth > 0 && read.textureWidth > 0 && (project.textureWidth != read.textureWidth || project.textureHeight != read.textureHeight))
				lines.add("Warning: the texture size of the file is " + project.textureWidth + "x" + project.textureHeight + ", the model uses " + read.textureWidth + "x" + read.textureHeight);

			if (!report.cleared.isEmpty())
				lines.add("Parts without a bone in the file, their boxes were removed: " + String.join(", ", report.cleared));

			if (!report.merged.isEmpty())
				lines.add("Bones that are not parts of the model (their cubes were added to the part above, they do not move on their own): " + String.join(", ", report.merged));

			for (String warning : project.warnings)
				lines.add("Warning: " + warning);

			for (String warning : report.warnings)
				lines.add("Warning: " + warning);

			for (String line : lines)
				Extractor.LOGGER.info("Pack model for {}: {}", id, line);
		}
		catch (RuntimeException ex) {
			lines.add("Failed: " + ex);
			Extractor.LOGGER.error("Pack model for {} failed", id, ex);
		}
	}
}

package com.assetsextractor.core;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Replaces the boxes of the parts of a LLibrary model with the cubes of an edited edited model file. The parts, their pivots, their
 * rotations and the code that animates them stay as they are, so the animations of the mod keep working on the new shapes.
 * <p>
 * Parts are matched by name (the group name in the project is the name of the field of the model class). Boxes are created with the constructor
 * of LLibrary's {@code ModelBox}, {@code (texU, texV, x, y, z, dx, dy, dz, deltaX, deltaY, deltaZ, mirror, texW, texH)}, and put into the public
 * {@code cubeList} of the part.
 */
public final class LLibraryPatcher {
	private LLibraryPatcher() {}

	public static final class Report {
		public int partsPatched;
		public int cubesWritten;
		/** Parts of the model that have no group in the project: their boxes were removed */
		public final List<String> cleared = new ArrayList<>();
		/** Groups that are not parts of the model: their cubes went to the nearest part above them */
		public final List<String> merged = new ArrayList<>();
		public final List<String> warnings = new ArrayList<>();
		public boolean applied;
	}

	private static final class Slot {
		Object part;
		float[] abs;
		final List<EditedModel.AbsCube> cubes = new ArrayList<>();
	}

	/** @param read the model as the exporter read it (the same hierarchy as in the exported project) */
	public static Report apply(Object model, LLibraryReader.Result read, EditedModel.Result project) {
		final Report report = new Report();
		final Map<String, Slot> slots = new LinkedHashMap<>();

		for (PartNode root : read.roots)
			collect(root, new float[3], read, slots);

		if (project.groups.isEmpty()) {
			report.warnings.add("The project has no groups: nothing was changed");

			return report;
		}

		for (Map.Entry<String, List<EditedModel.AbsCube>> entry : project.cubes.entrySet()) {
			final String group = entry.getKey();
			Slot slot = slots.get(group);

			if (slot == null) {
				String ancestor = project.parentOf.get(group);

				while (ancestor != null && !slots.containsKey(ancestor))
					ancestor = project.parentOf.get(ancestor);

				if (ancestor == null) {
					if (!entry.getValue().isEmpty())
						report.warnings.add("The group '" + group + "' is not a part of the model and has no part above it: its cubes were ignored");

					continue;
				}

				slot = slots.get(ancestor);

				if (!entry.getValue().isEmpty())
					report.merged.add(group + " -> " + ancestor);
			}

			slot.cubes.addAll(entry.getValue());
		}

		final Constructor<?> constructor = boxConstructor(slots);

		if (constructor == null) {
			report.warnings.add("The box class of the model was not found: nothing was changed");

			return report;
		}

		// build everything first, change the model only when all boxes exist
		final Map<Slot, List<Object>> built = new LinkedHashMap<>();

		try {
			for (Map.Entry<String, Slot> entry : slots.entrySet()) {
				final Slot slot = entry.getValue();
				final float texW = positive(Reflect.getFloat(slot.part, "textureWidth", read.textureWidth), read.textureWidth);
				final float texH = positive(Reflect.getFloat(slot.part, "textureHeight", read.textureHeight), read.textureHeight);
				final List<Object> boxes = new ArrayList<>();

				for (EditedModel.AbsCube cube : slot.cubes) {
					boxes.add(constructor.newInstance(Math.round(cube.u), Math.round(cube.v),
							cube.min[0] - slot.abs[0], cube.min[1] - slot.abs[1], cube.min[2] - slot.abs[2],
							cube.size[0], cube.size[1], cube.size[2], cube.inflate, cube.inflate, cube.inflate, cube.mirror, texW, texH));
				}

				built.put(slot, boxes);

				if (!project.groups.contains(entry.getKey()))
					report.cleared.add(entry.getKey());
			}
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			report.warnings.add("A box could not be created (" + ex + "): nothing was changed");

			return report;
		}

		for (Map.Entry<Slot, List<Object>> entry : built.entrySet()) {
			if (!(Reflect.get(entry.getKey().part, "cubeList") instanceof List<?> list))
				continue;

			@SuppressWarnings("unchecked")
			final List<Object> target = (List<Object>) list;

			target.clear();
			target.addAll(entry.getValue());
			report.partsPatched++;
			report.cubesWritten += entry.getValue().size();
		}

		report.applied = true;

		return report;
	}

	private static float positive(float value, float fallback) {
		return value > 0 ? value : fallback;
	}

	private static void collect(PartNode node, float[] parentAbs, LLibraryReader.Result read, Map<String, Slot> slots) {
		final Slot slot = new Slot();
		final float[] abs = {parentAbs[0] + node.pivot[0], parentAbs[1] + node.pivot[1], parentAbs[2] + node.pivot[2]};

		slot.part = read.objects.get(node.name);
		slot.abs = abs;

		if (slot.part != null)
			slots.put(node.name, slot);

		for (PartNode child : node.children)
			collect(child, abs, read, slots);
	}

	/**
	 * The constructor of LLibrary's {@code ModelBox}: taken from a box the model already has (works wherever the library is bundled), else looked up
	 * as {@code AdvancedModelRenderer$ModelBox} through the class of a part
	 */
	private static Constructor<?> boxConstructor(Map<String, Slot> slots) {
		for (Slot slot : slots.values()) {
			if (Reflect.get(slot.part, "cubeList") instanceof List<?> list) {
				for (Object box : list) {
					if (box != null && box.getClass().getSimpleName().equals("ModelBox"))
						return constructorOf(box.getClass());
				}
			}
		}

		for (Slot slot : slots.values()) {
			for (Class<?> c = slot.part.getClass(); c != null; c = c.getSuperclass()) {
				if (!c.getSimpleName().equals("AdvancedModelRenderer"))
					continue;

				try {
					return constructorOf(Class.forName(c.getName() + "$ModelBox", true, c.getClassLoader()));
				}
				catch (ReflectiveOperationException ex) {
					return null;
				}
			}
		}

		return null;
	}

	private static Constructor<?> constructorOf(Class<?> box) {
		try {
			return box.getConstructor(int.class, int.class, float.class, float.class, float.class, float.class, float.class, float.class,
					float.class, float.class, float.class, boolean.class, float.class, float.class);
		}
		catch (NoSuchMethodException ex) {
			return null;
		}
	}
}

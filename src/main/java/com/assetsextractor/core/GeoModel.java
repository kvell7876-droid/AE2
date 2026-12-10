package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the model document ({@link ModelDocument}) as a Bedrock geometry file ({@code .geo.json}): a normal model file that Blockbench opens
 * (File > Open Model) and writes back (File > Export > Export Bedrock Geometry), and that {@link GeoImport} reads back.
 * <p>
 * Coordinates: the model code has y pointing down and the feet at y = 24, the file has y pointing up, {@code (x, y, z) -> (x, 24 - y, z)}.
 * Part pivots in the game are relative to the parent, in the file they are absolute (added up along the hierarchy, unrotated bind pose).
 * The bone {@code rotation} written for display is the CURRENT pose (the pose at the moment of the export), so Blockbench shows the model the
 * way it stands in game, not the crumpled rest pose. Cubes and pivots stay in the bind pose, so {@link LLibraryPatcher} (which reads only cubes)
 * is unaffected by this display choice.
 */
public final class GeoModel {
	/**
	 * Signs for the rotation (x, y, z) in the file. Flipping y is a reflection, which reverses the sense of rotations about x and z.
	 * Only the pose Blockbench shows depends on this; the cubes do not.
	 */
	private static final float[] ROTATION_SIGN = {-1, 1, -1};

	private GeoModel() {}

	public static String build(Map<String, Object> document, String name) {
		final float[] textureSize = floats(document.get("texture_size"));
		final List<Object> bones = new ArrayList<>();

		if (document.get("parts") instanceof List<?> parts) {
			for (Object part : parts) {
				if (part instanceof Map<?, ?> map)
					bone(asMap(map), null, new float[3], bones);
			}
		}

		final Map<String, Object> description = new LinkedHashMap<>();

		description.put("identifier", "geometry." + name.toLowerCase().replaceAll("[^a-z0-9_]", "_"));
		description.put("texture_width", textureSize.length > 0 ? (int) textureSize[0] : 64);
		description.put("texture_height", textureSize.length > 1 ? (int) textureSize[1] : 64);

		final Map<String, Object> geometry = new LinkedHashMap<>();

		geometry.put("description", description);
		geometry.put("bones", bones);

		final Map<String, Object> file = new LinkedHashMap<>();

		file.put("format_version", "1.12.0");
		file.put("minecraft:geometry", List.of(geometry));

		return Json.write(file);
	}

	private static void bone(Map<String, Object> part, String parent, float[] parentAbs, List<Object> out) {
		final String name = String.valueOf(part.get("name"));
		final float[] pivot = floats(part.get("pivot"));
		// display the CURRENT pose (how the model stands in game); fall back to the rest pose when there is no current one
		final float[] rotation = part.get("current_rotation") != null ? floats(part.get("current_rotation")) : floats(part.get("rotation"));
		// the absolute pivot in the model code's space (bind pose, unrotated)
		final float[] abs = {parentAbs[0] + at(pivot, 0), parentAbs[1] + at(pivot, 1), parentAbs[2] + at(pivot, 2)};

		final Map<String, Object> bone = new LinkedHashMap<>();

		bone.put("name", name);

		if (parent != null)
			bone.put("parent", parent);

		bone.put("pivot", new float[] {abs[0], 24 - abs[1], abs[2]});

		final float[] degrees = new float[3];
		boolean rotated = false;

		for (int i = 0; i < 3; i++) {
			degrees[i] = (float) Math.toDegrees(ROTATION_SIGN[i] * at(rotation, i));
			rotated |= Math.abs(degrees[i]) > 0.0001f;
		}

		if (rotated)
			bone.put("rotation", degrees);

		if (Boolean.FALSE.equals(part.get("rendered")))
			bone.put("neverrender", true);

		final List<Object> cubes = new ArrayList<>();

		if (part.get("cubes") instanceof List<?> list) {
			for (Object cubeObject : list) {
				if (cubeObject instanceof Map<?, ?> map) {
					final Map<String, Object> cube = cube(asMap(map), abs);

					if (cube != null)
						cubes.add(cube);
				}
			}
		}

		if (!cubes.isEmpty())
			bone.put("cubes", cubes);

		out.add(bone);

		if (part.get("children") instanceof List<?> children) {
			for (Object child : children) {
				if (child instanceof Map<?, ?> map)
					bone(asMap(map), name, abs, out);
			}
		}
	}

	/** Null for an empty box (size 0 in all directions; the "joint" parts of some models have one) */
	private static Map<String, Object> cube(Map<String, Object> cube, float[] abs) {
		final float[] origin = floats(cube.get("origin"));
		final float[] size = floats(cube.get("size"));
		final float[] inflate = floats(cube.get("inflate"));
		final float[] uv = floats(cube.get("uv"));
		final float sy = at(size, 1);

		if (at(size, 0) == 0 && sy == 0 && at(size, 2) == 0)
			return null;

		final Map<String, Object> out = new LinkedHashMap<>();

		out.put("origin", new float[] {abs[0] + at(origin, 0), 24 - (abs[1] + at(origin, 1) + sy), abs[2] + at(origin, 2)});
		out.put("size", new float[] {at(size, 0), sy, at(size, 2)});
		out.put("uv", new float[] {at(uv, 0), at(uv, 1)});

		if (at(inflate, 0) != 0)
			out.put("inflate", at(inflate, 0));

		if (Boolean.TRUE.equals(cube.get("mirror")))
			out.put("mirror", true);

		return out;
	}

	private static float at(float[] array, int index) {
		return index < array.length ? array[index] : 0;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Map<?, ?> map) {
		return (Map<String, Object>) map;
	}

	/** Reads a float array from a {@code float[]} (a document built in memory) or a list of numbers (a document read from a file) */
	static float[] floats(Object value) {
		if (value instanceof float[] array)
			return array;

		if (value instanceof List<?> list) {
			final float[] result = new float[list.size()];

			for (int i = 0; i < result.length; i++)
				result[i] = list.get(i) instanceof Number number ? number.floatValue() : 0;

			return result;
		}

		return new float[0];
	}
}

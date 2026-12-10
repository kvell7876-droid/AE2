package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads a Bedrock geometry file ({@code .geo.json}), the file Blockbench writes with File > Export > Export Bedrock Geometry (and the file the
 * export of this mod wrote, see {@link GeoModel}), into the cubes of every bone as absolute boxes in the coordinates of the game's model code.
 * <p>
 * In a Bedrock geometry file a cube is {@code origin} (its smallest corner) and {@code size}, with y pointing up, so the way back is
 * {@code (x, y, z) <- (x, 24 - y, z)}. Both the current format ({@code minecraft:geometry}) and the old one
 * ({@code geometry.name} at the top) are read. Only box UV is supported.
 */
public final class GeoImport {
	private GeoImport() {}

	public static EditedModel.Result read(Map<String, Object> file) {
		final EditedModel.Result result = new EditedModel.Result();
		Object bones = null;

		if (file.get("minecraft:geometry") instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first) {
			final Map<String, Object> geometry = asMap(first);

			if (list.size() > 1)
				result.warnings.add("The file has " + list.size() + " geometries, only the first one is read");

			if (geometry.get("description") instanceof Map<?, ?> description) {
				result.textureWidth = description.get("texture_width") instanceof Number n ? n.intValue() : 0;
				result.textureHeight = description.get("texture_height") instanceof Number n ? n.intValue() : 0;
			}

			bones = geometry.get("bones");
		}
		else {
			// the old format: {"format_version": "1.8.0", "geometry.name": {"texturewidth": 64, "textureheight": 64, "bones": [...]}}
			for (Map.Entry<String, Object> entry : file.entrySet()) {
				if (entry.getKey().startsWith("geometry.") && entry.getValue() instanceof Map<?, ?> geometry) {
					result.textureWidth = geometry.get("texturewidth") instanceof Number n ? n.intValue() : 0;
					result.textureHeight = geometry.get("textureheight") instanceof Number n ? n.intValue() : 0;
					bones = geometry.get("bones");

					break;
				}
			}
		}

		if (!(bones instanceof List<?> boneList)) {
			result.warnings.add("No bones were found in the file: is it a Bedrock geometry file (.geo.json)?");

			return result;
		}

		for (Object boneObject : boneList) {
			if (!(boneObject instanceof Map<?, ?> boneMap))
				continue;

			final Map<String, Object> bone = asMap(boneMap);
			final String name = String.valueOf(bone.get("name"));
			String unique = name;
			int n = 2;

			while (result.groups.contains(unique))
				unique = name + "_" + n++;

			if (!unique.equals(name))
				result.warnings.add("Two bones are named '" + name + "': the second one is read as '" + unique + "', which is not a part of the model");

			result.groups.add(unique);

			if (bone.get("parent") instanceof String parent)
				result.parentOf.put(unique, parent);

			final List<EditedModel.AbsCube> cubes = new ArrayList<>();

			result.cubes.put(unique, cubes);

			if (bone.get("cubes") instanceof List<?> cubeList) {
				for (Object cubeObject : cubeList) {
					if (cubeObject instanceof Map<?, ?> cubeMap) {
						final EditedModel.AbsCube cube = cube(asMap(cubeMap), bone, unique, result);

						if (cube != null) {
							cubes.add(cube);
							result.cubeCount++;
						}
					}
				}
			}
		}

		return result;
	}

	private static EditedModel.AbsCube cube(Map<String, Object> cube, Map<String, Object> bone, String boneName, EditedModel.Result result) {
		final float[] origin = GeoModel.floats(cube.get("origin"));
		final float[] size = GeoModel.floats(cube.get("size"));

		if (origin.length < 3 || size.length < 3)
			return null;

		if (!(cube.get("uv") instanceof List<?>) && cube.get("uv") != null) {
			result.warnings.add(bone.get("name") + ": a cube uses per-face UV, which the model cannot do; the cube was ignored (use Box UV in Blockbench)");

			return null;
		}

		if (cube.get("rotation") != null) {
			for (float angle : GeoModel.floats(cube.get("rotation"))) {
				if (Math.abs(angle) > 0.001f) {
					result.warnings.add(bone.get("name") + ": the rotation of a cube is not supported and was ignored (rotate the bone, or build the shape from straight cubes)");

					break;
				}
			}
		}

		final EditedModel.AbsCube out = new EditedModel.AbsCube();
		final float loX = Math.min(origin[0], origin[0] + size[0]);
		final float hiX = Math.max(origin[0], origin[0] + size[0]);
		final float loY = Math.min(origin[1], origin[1] + size[1]);
		final float hiY = Math.max(origin[1], origin[1] + size[1]);
		final float loZ = Math.min(origin[2], origin[2] + size[2]);
		final float hiZ = Math.max(origin[2], origin[2] + size[2]);

		out.size[0] = hiX - loX;
		out.size[1] = hiY - loY;
		out.size[2] = hiZ - loZ;

		if (out.size[0] == 0 && out.size[1] == 0 && out.size[2] == 0)
			return null;

		// back from the coordinates of the file to the model code: y is flipped around 24
		out.min[0] = loX;
		out.min[1] = 24 - hiY;
		out.min[2] = loZ;
		out.inflate = cube.get("inflate") instanceof Number number ? number.floatValue() : 0;
		out.mirror = cube.get("mirror") instanceof Boolean flag ? flag : Boolean.TRUE.equals(bone.get("mirror"));

		final float[] uv = GeoModel.floats(cube.get("uv"));

		out.u = uv.length > 0 ? uv[0] : 0;
		out.v = uv.length > 1 ? uv[1] : 0;

		if (Math.abs(out.u - Math.round(out.u)) > 0.01f || Math.abs(out.v - Math.round(out.v)) > 0.01f)
			result.warnings.add(bone.get("name") + ": the UV (" + out.u + ", " + out.v + ") is not a whole number of pixels, it was rounded");

		return out;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Map<?, ?> map) {
		return (Map<String, Object>) map;
	}
}

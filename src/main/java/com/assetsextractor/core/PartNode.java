package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One bone (part) of a model: its pose, its boxes and its child bones */
public final class PartNode {
	public String name;
	/** The rest pose: the pivot point and the rotation (radians) the model starts with */
	public float[] pivot = new float[3];
	public float[] rotation = new float[3];
	/** The pose at the moment of the export (an animation may be running), for information */
	public float[] currentPivot = new float[3];
	public float[] currentRotation = new float[3];
	public float[] scale = {1, 1, 1};
	public float opacity = 1;
	public boolean hidden;
	/** False for a part the model never draws (a helper bone that only holds a pose, or the root of a branch that is not drawn) */
	public boolean rendered = true;
	public final List<CubeNode> cubes = new ArrayList<>();
	public final List<PartNode> children = new ArrayList<>();

	public Map<String, Object> toMap() {
		final Map<String, Object> map = new LinkedHashMap<>();

		map.put("name", name);
		map.put("pivot", pivot);
		map.put("rotation", rotation);

		if (differs(pivot, currentPivot) || differs(rotation, currentRotation)) {
			map.put("current_pivot", currentPivot);
			map.put("current_rotation", currentRotation);
		}

		if (scale[0] != 1 || scale[1] != 1 || scale[2] != 1)
			map.put("scale", scale);

		if (opacity != 1)
			map.put("opacity", opacity);

		if (hidden)
			map.put("hidden", true);

		if (!rendered)
			map.put("rendered", false);

		final List<Object> cubeList = new ArrayList<>();

		for (CubeNode cube : cubes)
			cubeList.add(cube.toMap());

		map.put("cubes", cubeList);

		if (!children.isEmpty()) {
			final List<Object> childList = new ArrayList<>();

			for (PartNode child : children)
				childList.add(child.toMap());

			map.put("children", childList);
		}

		return map;
	}

	private static boolean differs(float[] a, float[] b) {
		for (int i = 0; i < a.length; i++) {
			if (Math.abs(a[i] - b[i]) > 0.0005f)
				return true;
		}

		return false;
	}

	public int countParts() {
		int count = 1;

		for (PartNode child : children)
			count += child.countParts();

		return count;
	}

	public int countCubes() {
		int count = cubes.size();

		for (PartNode child : children)
			count += child.countCubes();

		return count;
	}
}

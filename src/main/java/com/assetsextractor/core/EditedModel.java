package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What was read from an edited model file: the cubes of every bone, as absolute boxes in the coordinates of the game's model code */
public final class EditedModel {
	private EditedModel() {}

	/** A box in the absolute (unrotated) space of the model code */
	public static final class AbsCube {
		public final float[] min = new float[3];
		public final float[] size = new float[3];
		public float inflate;
		public float u;
		public float v;
		public boolean mirror;
	}

	public static final class Result {
		/** Cubes by bone name, in the order of the file; every bone of the file has an entry (maybe empty) */
		public final Map<String, List<AbsCube>> cubes = new LinkedHashMap<>();
		/** The parent bone of a bone (a root bone has none) */
		public final Map<String, String> parentOf = new HashMap<>();
		public final Set<String> groups = new LinkedHashSet<>();
		public int textureWidth;
		public int textureHeight;
		public int cubeCount;
		public final List<String> warnings = new ArrayList<>();
	}
}

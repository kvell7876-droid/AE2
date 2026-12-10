package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One box of a model part: where it is, how big it is and where its texture is (box UV layout, like a vanilla cube) */
public final class CubeNode {
	/** The corner with the smallest coordinates, before the inflate is applied */
	public float[] origin = new float[3];
	public float[] size = new float[3];
	/** How much the box is grown on every side (x, y, z) */
	public float[] inflate = new float[3];
	/** The top left corner of the box's texture area, in pixels */
	public float u;
	public float v;
	public boolean mirror;
	/** False when the six faces of the box do not follow the box UV layout; then {@link #faces} has the real rectangles */
	public boolean uvExact = true;
	/** Only when not exact: for each face minU, minV, maxU, maxV in pixels */
	public final List<float[]> faces = new ArrayList<>();

	public Map<String, Object> toMap() {
		final Map<String, Object> map = new LinkedHashMap<>();

		map.put("origin", origin);
		map.put("size", size);

		if (inflate[0] != 0 || inflate[1] != 0 || inflate[2] != 0)
			map.put("inflate", inflate);

		map.put("uv", new float[] {u, v});

		if (mirror)
			map.put("mirror", true);

		if (!uvExact) {
			map.put("uv_exact", false);
			map.put("faces", new ArrayList<>(faces));
		}

		return map;
	}
}

package com.assetsextractor.core;

/** Paths of a resource pack */
public final class GeoPaths {
	private GeoPaths() {}

	/** {@code mod:textures/entity/foo.png -> assets/mod/textures/entity/foo.png} */
	public static String toPath(String location) {
		final int colon = location.indexOf(':');

		return colon < 0 ? "assets/minecraft/" + location : "assets/" + location.substring(0, colon) + "/" + location.substring(colon + 1);
	}
}

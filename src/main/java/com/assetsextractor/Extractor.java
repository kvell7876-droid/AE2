package com.assetsextractor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared constants */
public final class Extractor {
	public static final String MODID = "assets_extractor";
	public static final Logger LOGGER = LoggerFactory.getLogger("AssetsExtractor");

	/** Folder of the addon in a resource pack: {@code assets/<namespace>/assets_extractor/...} */
	public static final String PACK = "assets_extractor";

	/** Pack format of resource packs for Minecraft 1.21 - 1.21.1 */
	public static final int PACK_FORMAT = 34;

	private Extractor() {}
}

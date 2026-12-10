package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The data read from a model, in one tree, before it is written as the model file */
public final class ModelDocument {
	public static final String FORMAT = "assets_extractor:model";
	public static final int VERSION = 1;

	private ModelDocument() {}

	/**
	 * @param kind {@code entity}, {@code armor} or {@code item}
	 * @param id id of the entity type or the item
	 */
	/** The intermediate data of an export, as a map; {@link GeoModel} writes it as the model file */
	public static Map<String, Object> buildMap(String kind, String id, String modelClass, String rendererClass, String texture, LLibraryReader.Result model) {
		final Map<String, Object> document = new LinkedHashMap<>();

		document.put("format", FORMAT);
		document.put("format_version", VERSION);
		document.put("model_type", LLibraryReader.TYPE);
		document.put("model_type_info", "Parts built in code with LLibrary's AdvancedModelRenderer.addBox (old style, not a LayerDefinition). See FORMAT.txt next to this file in the archive.");

		final Map<String, Object> source = new LinkedHashMap<>();

		source.put("kind", kind);
		source.put("id", id);
		source.put("model_class", modelClass);
		source.put("renderer_class", rendererClass);
		source.put("texture", texture);
		document.put("source", source);

		document.put("texture_size", new float[] {model.textureWidth, model.textureHeight});

		final List<String> notes = new ArrayList<>();

		notes.add("Units: pixels (1/16 block) in the model space of the game, +y points down. Rotations are in radians.");
		notes.add("pivot and rotation are the rest pose. current_* (only if different) is the pose at the moment of the export.");
		notes.add("A cube is a box: origin (smallest corner, before inflate), size, inflate, uv (top left of its texture area, pixels) and mirror, as in a vanilla cube.");
		notes.add("The name of a part is the name of the field that holds it in the model class. The mod's code finds and animates parts by these names: do not rename or delete them.");
		document.put("notes", notes);

		final List<Object> parts = new ArrayList<>();

		for (PartNode root : model.roots)
			parts.add(root.toMap());

		document.put("parts", parts);

		return document;
	}
}

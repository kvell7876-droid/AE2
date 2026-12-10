package com.assetsextractor.core;

/** The text file {@code FORMAT.txt} that goes into every export: says which model format the files are in and how to work with them */
public final class FormatDoc {
	private FormatDoc() {}

	public static String entity(String modVersion, String id, String modelClass, String rendererClass, String packPath, String texture, boolean textureCopied, LLibraryReader.Result model) {
		final StringBuilder t = new StringBuilder();

		t.append("ASSETSEXTRACTOR EXPORT\n======================\n\n");
		t.append("Exported:  entity ").append(id).append('\n');
		t.append("Exporter:  AssetsExtractor ").append(modVersion).append("\n\n");

		t.append("MODEL FORMAT\n------------\n");
		t.append("Source:  ").append(LLibraryReader.TYPE).append('\n');
		t.append("  The model of this mob is NOT a model file. The mod builds it in code, box by box, with LLibrary's AdvancedModelRenderer.addBox\n");
		t.append("  (the old style). There is no .json model in the mod's jar to copy, so AssetsExtractor read the finished model from the running game.\n");
		t.append("Model class:    ").append(modelClass).append('\n');
		t.append("Renderer class: ").append(rendererClass).append('\n');
		t.append("Written as:     Bedrock geometry (.geo.json, format_version 1.12.0)\n");
		t.append("  A normal model file. Blockbench opens it with File > Open Model and writes it with File > Export > Export Bedrock Geometry.\n");
		t.append("  Bones with a pivot and a rotation, and cubes in Box UV (origin, size, uv, inflate, mirror). Units are pixels (1/16 of a block), y points up.\n");
		t.append("  ").append(model.partCount).append(" bones, ").append(model.cubeCount).append(" cubes, texture size ").append(model.textureWidth).append('x').append(model.textureHeight).append(".\n\n");

		t.append("CONTENT OF THIS ARCHIVE\n-----------------------\n");
		t.append("pack.mcmeta       makes this archive a resource pack (it can be put into resourcepacks/)\n");
		t.append(packPath).append("\n                  the model, already at the place of a resource pack where the game will look for an edited model\n");

		if (textureCopied)
			t.append(GeoPaths.toPath(texture)).append("\n                  the texture of the mob, at the exact place where the game looks for it\n");
		else
			t.append("(no texture)      the texture ").append(texture).append(" could not be read from the loaded resources\n");

		t.append("FORMAT.txt        this file\nREPORT.txt        what was found, and warnings\n\n");

		t.append("HOW TO CHANGE THE MODEL IN YOUR RESOURCE PACK\n---------------------------------------------\n");
		t.append("1. Open the .geo.json above in Blockbench (File > Open Model). Blockbench does not load the texture by itself: add the PNG of the\n");
		t.append("   mob from this archive (drag it into Blockbench, or Textures panel > Load Texture).\n");
		t.append("2. Edit the shapes: move, resize and add cubes, change their texture position (keep Box UV).\n");
		t.append("3. Save with File > Export > Export Bedrock Geometry, over the same file name.\n");
		t.append("4. Put the file into your resource pack at exactly the same path as in this archive:\n   ").append(packPath).append("\n");
		t.append("5. Players need AssetsExtractor installed (a resource pack alone cannot change a model that a mod builds in code). In the game press F3+T,\n");
		t.append("   look at the mob and run /assetsextractor check to see whether the file was applied.\n");
		t.append("The texture needs no mod: edit the PNG (keep its size) and put it into your pack at the same path as in this archive.\n\n");

		t.append("WHAT IS REPLACED\n----------------\n");
		t.append("Only the shapes of the parts (cubes, sizes, texture positions). The parts, their pivots and rotations, and the animation code of the mod\n");
		t.append("stay as they are, so the animations keep working on your shapes. Pivots and rotations changed in Blockbench are NOT applied.\n\n");

		t.append("Keep in mind:\n");
		t.append(" - The mod's code finds and moves the parts by name (a bone is named after the field of the model class that holds the part). Do not\n");
		t.append("   rename or delete bones. You can change their cubes freely.\n");
		t.append(" - Animations (walking, attacks) are not part of the model: the mod's code moves the parts. They are not exported.\n");
		t.append(" - The pose in the file is the rest pose of the model (often a T-pose), not the pose the mob has in the game. Blockbench may show some\n");
		t.append("   rotations differently from the game; this does not affect the cubes.\n");
		t.append(" - Cubes of size 0 (joint parts have many) are left out. Do not rotate single cubes and keep Box UV: both are ignored (with a warning).\n");
		t.append(" - New bones you add cannot move on their own: their cubes are added to the part above them.\n");

		if (!model.unrendered.isEmpty())
			t.append(" - The model never draws these root parts (helper bones that only hold a pose; marked \"neverrender\"): ").append(String.join(", ", model.unrendered)).append(".\n");

		if (!model.unnamed.isEmpty())
			t.append(" - ").append(model.unnamed.size()).append(" part(s) are not held by any field of the model class and got generated names (")
					.append(String.join(", ", model.unnamed)).append("). The mod's code may not use them.\n");

		if (model.inexactCubes > 0)
			t.append(" - ").append(model.inexactCubes).append(" cube(s) do not follow the usual box UV layout, so their texture position in the file is only approximate (see REPORT.txt).\n");

		return t.toString();
	}
}

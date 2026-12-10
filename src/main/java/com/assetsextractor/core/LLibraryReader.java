package com.assetsextractor.core;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads a model built with LLibrary's {@code AdvancedModelBase} (the old style: boxes created in code with {@code addBox}, like the
 * Ferrous Wroughtnaut of Mowzie's Mobs). Everything is read by reflection and by field name, so nothing is compiled against LLibrary.
 * <p>
 * How the data is found (checked against the bytecode of LLibrary 1.21.1):
 * <ul>
 * <li>{@code BasicModelBase.boxList} lists all parts; {@code BasicModelRenderer.childModels} gives the hierarchy;</li>
 * <li>the name of a part is the name of the field of the model class that holds it ({@code chest}, {@code axeBladeLeft}...);</li>
 * <li>a box ({@code ModelBox}) keeps {@code posX1..posZ2} (origin and origin + size, without inflate) and six quads with the UV of every vertex;
 * the texture corner, the inflate and the mirror flag are calculated back from the quads and checked against the box UV layout.</li>
 * </ul>
 */
public final class LLibraryReader {
	public static final String TYPE = "llibrary_advanced_model";

	/** Allowed difference (in pixels) between the calculated layout and the real quads */
	private static final float EPSILON = 0.02f;

	/** Tells whether a root part is really drawn by the model (asked by hiding it and drawing the model) */
	public interface Probe {
		boolean isRendered(Object rootPart);
	}

	public static final class Result {
		public final List<PartNode> roots = new ArrayList<>();
		public int textureWidth;
		public int textureHeight;
		public int partCount;
		public int cubeCount;
		/** Boxes whose faces do not follow the box UV layout */
		public int inexactCubes;
		/** Parts that no field of the model class holds, so they got a generated name */
		public final List<String> unnamed = new ArrayList<>();
		/** Root parts that the model does not draw */
		public final List<String> unrendered = new ArrayList<>();
		public final List<String> warnings = new ArrayList<>();
		/** The part objects of the model by their names, so a changed model can be written back */
		public final Map<String, Object> objects = new LinkedHashMap<>();
		/** True when the saved rest pose was empty and the current pose was written as the rest pose */
		public boolean currentPoseAsRest;
	}

	private LLibraryReader() {}

	/** Is this the model class of LLibrary ({@code BasicModelBase} or {@code AdvancedModelBase} is among its superclasses) */
	public static boolean supports(Object model) {
		return model != null && Reflect.hasSuperNamed(model.getClass(), "BasicModelBase");
	}

	public static Result read(Object model) {
		return read(model, null);
	}

	/**
	 * @param probe tells which root parts are drawn; without it all roots count as drawn. A part can be the child of several parts
	 * (Mowzie's models do that with helper bones): it is placed under the first parent that is drawn.
	 */
	public static Result read(Object model, Probe probe) {
		final Result result = new Result();

		result.textureWidth = Reflect.getInt(model, "textureWidth", 0);
		result.textureHeight = Reflect.getInt(model, "textureHeight", 0);

		final List<Object> all = new ArrayList<>();
		final Map<Object, Boolean> seen = new IdentityHashMap<>();
		final Map<Object, Boolean> isChild = new IdentityHashMap<>();
		final Map<Object, List<Object>> parents = new IdentityHashMap<>();

		if (Reflect.get(model, "boxList") instanceof List<?> boxList) {
			for (Object part : boxList)
				collect(part, all, seen, isChild, parents);
		}
		else
			result.warnings.add("The model has no boxList: no parts were found");

		final Map<Object, String> names = names(model, all, result);

		result.currentPoseAsRest = restPoseIsEmpty(all);

		if (result.currentPoseAsRest)
			result.warnings.add("The rest pose of the model is empty (updateDefaultPose was never called): the pose at the moment of the export was written as the rest pose");

		final Map<Object, Boolean> built = new IdentityHashMap<>();
		final List<Object> roots = new ArrayList<>();

		for (Object part : all) {
			if (!isChild.containsKey(part))
				roots.add(part);
		}

		// the drawn roots are built first, so a part with several parents goes under the one that is drawn
		final List<Object> hidden = new ArrayList<>();

		for (Object root : roots) {
			if (probe == null || probe.isRendered(root))
				result.roots.add(node(root, names, parents, built, result));
			else
				hidden.add(root);
		}

		for (Object root : hidden) {
			final PartNode node = node(root, names, parents, built, result);

			node.rendered = false;
			result.unrendered.add(node.name);
			result.roots.add(node);
		}

		if (!result.unrendered.isEmpty())
			result.warnings.add("Not drawn by the model (kept in the file as rendered=false): " + String.join(", ", result.unrendered));

		for (PartNode root : result.roots) {
			result.partCount += root.countParts();
			result.cubeCount += root.countCubes();
		}

		return result;
	}

	private static boolean isPart(Object value) {
		return value != null && Reflect.hasSuperNamed(value.getClass(), "BasicModelRenderer");
	}

	private static void collect(Object part, List<Object> all, Map<Object, Boolean> seen, Map<Object, Boolean> isChild, Map<Object, List<Object>> parents) {
		if (!isPart(part) || seen.containsKey(part))
			return;

		seen.put(part, Boolean.TRUE);
		all.add(part);

		if (Reflect.get(part, "childModels") instanceof List<?> children) {
			for (Object child : children) {
				if (isPart(child)) {
					isChild.put(child, Boolean.TRUE);
					parents.computeIfAbsent(child, key -> new ArrayList<>()).add(part);
					collect(child, all, seen, isChild, parents);
				}
			}
		}
	}

	/** The name of every part: the name of the field of the model class that holds it (also arrays and lists: {@code tail_0}, {@code tail_1}) */
	private static Map<Object, String> names(Object model, List<Object> all, Result result) {
		final Map<Object, String> names = new IdentityHashMap<>();

		for (Class<?> c = model.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()))
					continue;

				final Object value;

				try {
					field.setAccessible(true);
					value = field.get(model);
				}
				catch (ReflectiveOperationException | RuntimeException ex) {
					continue;
				}

				if (isPart(value))
					names.putIfAbsent(value, field.getName());
				else if (value instanceof Object[] array) {
					for (int i = 0; i < array.length; i++) {
						if (isPart(array[i]))
							names.putIfAbsent(array[i], field.getName() + "_" + i);
					}
				}
				else if (value instanceof List<?> list && !(value == Reflect.get(model, "boxList"))) {
					for (int i = 0; i < list.size(); i++) {
						if (isPart(list.get(i)))
							names.putIfAbsent(list.get(i), field.getName() + "_" + i);
					}
				}
			}
		}

		// names have to be unique (they are the keys of the model file)
		final Set<String> used = new HashSet<>();

		for (int i = 0; i < all.size(); i++) {
			final Object part = all.get(i);
			String name = names.get(part);

			if (name == null) {
				name = "part_" + i;
				result.unnamed.add(name);
			}

			String unique = name;
			int n = 2;

			while (!used.add(unique))
				unique = name + "_" + n++;

			names.put(part, unique);
		}

		return names;
	}

	/** True when no part has a saved rest pose, but some part is posed now */
	private static boolean restPoseIsEmpty(List<Object> all) {
		boolean posedNow = false;

		for (Object part : all) {
			if (nonZero(part, "defaultPosition") || nonZero(part, "defaultRotation"))
				return false;

			if (nonZero(part, "rotationPoint") || nonZero(part, "rotateAngle"))
				posedNow = true;
		}

		return posedNow;
	}

	private static boolean nonZero(Object part, String prefix) {
		return Reflect.getFloat(part, prefix + "X", 0) != 0 || Reflect.getFloat(part, prefix + "Y", 0) != 0 || Reflect.getFloat(part, prefix + "Z", 0) != 0;
	}

	private static PartNode node(Object part, Map<Object, String> names, Map<Object, List<Object>> parents, Map<Object, Boolean> built, Result result) {
		final PartNode node = new PartNode();

		built.put(part, Boolean.TRUE);

		node.name = names.get(part);
		result.objects.put(node.name, part);
		node.currentPivot = vector(part, "rotationPoint", null);
		node.currentRotation = vector(part, "rotateAngle", null);
		node.pivot = result.currentPoseAsRest ? node.currentPivot : vector(part, "defaultPosition", node.currentPivot);
		node.rotation = result.currentPoseAsRest ? node.currentRotation : vector(part, "defaultRotation", node.currentRotation);
		node.scale = new float[] {Reflect.getFloat(part, "scaleX", 1), Reflect.getFloat(part, "scaleY", 1), Reflect.getFloat(part, "scaleZ", 1)};
		node.opacity = Reflect.getFloat(part, "opacity", 1);
		node.hidden = !Reflect.getBool(part, "showModel", true) || Boolean.TRUE.equals(Reflect.call(part, "isHidden"));

		float texW = Reflect.getFloat(part, "textureWidth", result.textureWidth);
		float texH = Reflect.getFloat(part, "textureHeight", result.textureHeight);

		if (texW <= 0)
			texW = result.textureWidth;

		if (texH <= 0)
			texH = result.textureHeight;

		if (Reflect.get(part, "cubeList") instanceof List<?> cubes) {
			for (Object box : cubes) {
				final CubeNode cube = cube(box, texW, texH, node.name, result);

				if (cube != null)
					node.cubes.add(cube);
			}
		}

		if (Reflect.get(part, "childModels") instanceof List<?> children) {
			for (Object child : children) {
				if (!isPart(child))
					continue;

				if (!built.containsKey(child))
					node.children.add(node(child, names, parents, built, result));
				else if (parents.getOrDefault(child, List.of()).size() > 1)
					result.warnings.add(names.get(child) + " is a child of several parts (" + parentNames(child, names, parents) + "); it is kept under the first one that is drawn, not under " + node.name);
			}
		}

		return node;
	}

	private static String parentNames(Object child, Map<Object, String> names, Map<Object, List<Object>> parents) {
		final List<String> list = new ArrayList<>();

		for (Object parent : parents.getOrDefault(child, List.of()))
			list.add(names.get(parent));

		return String.join(", ", list);
	}

	private static float[] vector(Object part, String prefix, float[] fallback) {
		final float[] zero = {0, 0, 0};
		final float[] base = fallback == null ? zero : fallback;

		return new float[] {Reflect.getFloat(part, prefix + "X", base[0]), Reflect.getFloat(part, prefix + "Y", base[1]), Reflect.getFloat(part, prefix + "Z", base[2])};
	}

	/**
	 * Calculates the box back from its quads. The constructor of the box is {@code (texU, texV, x, y, z, dx, dy, dz, deltaX, deltaY, deltaZ, mirror, texW, texH)}:
	 * {@code pos1 = (x, y, z)}, {@code pos2 = pos1 + (dx, dy, dz)}, the vertices are grown by delta, and the quads use the box layout:
	 * down (u1..u2, v0..v1), up (u2..u3, v0..v1), west (u0..u1, v1..v2), north (u1..u2, v1..v2), east (u2..u4, v1..v2), south (u4..u5, v1..v2).
	 */
	private static CubeNode cube(Object box, float texW, float texH, String owner, Result result) {
		if (box == null)
			return null;

		if (Reflect.field(box.getClass(), "posX1") == null) {
			result.warnings.add(owner + ": a box of the type " + box.getClass().getName() + " is not supported and was skipped");

			return null;
		}

		final CubeNode cube = new CubeNode();
		final float x1 = Reflect.getFloat(box, "posX1", 0);
		final float y1 = Reflect.getFloat(box, "posY1", 0);
		final float z1 = Reflect.getFloat(box, "posZ1", 0);
		final float dx = Reflect.getFloat(box, "posX2", 0) - x1;
		final float dy = Reflect.getFloat(box, "posY2", 0) - y1;
		final float dz = Reflect.getFloat(box, "posZ2", 0) - z1;

		cube.origin = new float[] {x1, y1, z1};
		cube.size = new float[] {dx, dy, dz};

		if (!(Reflect.get(box, "quads") instanceof Object[] quads) || quads.length == 0 || texW <= 0 || texH <= 0) {
			cube.uvExact = false;
			result.inexactCubes++;
			result.warnings.add(owner + ": a box has no readable faces or the texture size is unknown, its texture position was not exported");

			return cube;
		}

		final int n = quads.length;
		final float[][] rects = new float[n][];
		final float[][] normals = new float[n][];
		final float[][] vertexMin = new float[n][];
		final float[][] vertexMax = new float[n][];
		final float[] allMin = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};

		for (int i = 0; i < n; i++) {
			final Object[] vertices = Reflect.get(quads[i], "vertexPositions") instanceof Object[] array ? array : new Object[0];
			final float[] rect = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
			final float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
			final float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

			for (Object vertex : vertices) {
				final Object position = Reflect.get(vertex, "position");
				final float u = Reflect.getFloat(vertex, "textureU", 0) * texW;
				final float v = Reflect.getFloat(vertex, "textureV", 0) * texH;

				rect[0] = Math.min(rect[0], u);
				rect[1] = Math.min(rect[1], v);
				rect[2] = Math.max(rect[2], u);
				rect[3] = Math.max(rect[3], v);

				final float[] p = {Reflect.getFloat(position, "x", 0), Reflect.getFloat(position, "y", 0), Reflect.getFloat(position, "z", 0)};

				for (int k = 0; k < 3; k++) {
					min[k] = Math.min(min[k], p[k]);
					max[k] = Math.max(max[k], p[k]);
					allMin[k] = Math.min(allMin[k], p[k]);
				}
			}

			final Object normal = Reflect.get(quads[i], "normal");

			rects[i] = rect;
			normals[i] = new float[] {Reflect.getFloat(normal, "x", 0), Reflect.getFloat(normal, "y", 0), Reflect.getFloat(normal, "z", 0)};
			vertexMin[i] = min;
			vertexMax[i] = max;
		}

		// the inflate: how far the vertices stick out of the box on the low side
		for (int k = 0; k < 3; k++) {
			final float grown = cube.origin[k] - allMin[k];

			cube.inflate[k] = Math.abs(grown) < 0.0001f ? 0 : grown;
		}

		// the texture corner: the down face is (u1..u2, v0..v1), u1 = texU + dz
		int down = -1;

		for (int i = 0; i < n; i++) {
			if (normals[i][1] < -0.5f)
				down = i;
		}

		if (down >= 0) {
			cube.u = clean(rects[down][0] - dz);
			cube.v = clean(rects[down][1]);
		}
		else
			cube.uvExact = false;

		// the mirror flag: the face at the lowest x is the west face (starts at texU), or, if mirrored, the east face (starts at texU + dz + dx)
		if (down >= 0) {
			for (int i = 0; i < n; i++) {
				final boolean sideFace = Math.abs(normals[i][0]) > 0.5f;
				final boolean atLowX = Math.abs(vertexMin[i][0] - allMin[0]) < 0.001f && Math.abs(vertexMax[i][0] - vertexMin[i][0]) < 0.001f;

				if (sideFace && atLowX) {
					if (Math.abs(rects[i][0] - cube.u) < EPSILON)
						cube.mirror = false;
					else if (Math.abs(rects[i][0] - (cube.u + dz + dx)) < EPSILON)
						cube.mirror = true;

					break;
				}
			}

			cube.uvExact = matchesLayout(cube, rects);
		}

		if (!cube.uvExact) {
			result.inexactCubes++;
			result.warnings.add(owner + ": a box does not follow the box UV layout, the real face rectangles are in the file (\"faces\")");

			for (float[] rect : rects)
				cube.faces.add(new float[] {clean(rect[0]), clean(rect[1]), clean(rect[2]), clean(rect[3])});
		}

		return cube;
	}

	/** Do the six real face rectangles equal the six rectangles of the box UV layout (in any order) */
	private static boolean matchesLayout(CubeNode cube, float[][] rects) {
		final float dx = cube.size[0];
		final float dy = cube.size[1];
		final float dz = cube.size[2];
		final float u0 = cube.u;
		final float u1 = u0 + dz;
		final float u2 = u1 + dx;
		final float u3 = u2 + dx;
		final float u4 = u2 + dz;
		final float u5 = u4 + dx;
		final float v0 = cube.v;
		final float v1 = v0 + dz;
		final float v2 = v1 + dy;
		final float[][] expected = {
				{u1, v0, u2, v1}, {u2, v0, u3, v1}, {u0, v1, u1, v2}, {u1, v1, u2, v2}, {u2, v1, u4, v2}, {u4, v1, u5, v2}
		};

		if (rects.length != expected.length)
			return false;

		final boolean[] used = new boolean[rects.length];

		for (float[] want : expected) {
			boolean found = false;

			for (int i = 0; i < rects.length && !found; i++) {
				if (used[i])
					continue;

				if (Math.abs(rects[i][0] - want[0]) < EPSILON && Math.abs(rects[i][1] - want[1]) < EPSILON
						&& Math.abs(rects[i][2] - want[2]) < EPSILON && Math.abs(rects[i][3] - want[3]) < EPSILON) {
					used[i] = true;
					found = true;
				}
			}

			if (!found)
				return false;
		}

		return true;
	}

	/** Removes the float noise of the division by the texture size: 63.99998 becomes 64 */
	private static float clean(float value) {
		final float rounded = Math.round(value);

		return Math.abs(value - rounded) < 0.005f ? rounded : Math.round(value * 1000f) / 1000f;
	}
}

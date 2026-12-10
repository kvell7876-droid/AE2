package com.assetsextractor.export;

import com.assetsextractor.Extractor;
import com.assetsextractor.core.LLibraryReader;
import com.assetsextractor.core.Reflect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.Model;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * Finds out which root parts of a model are really drawn: draws the model into a counting vertex consumer (nothing reaches the screen),
 * then hides one root at a time and sees whether the number of vertices drops. Some models keep helper bones (they only hold a pose) that
 * the model never draws, and one part can be the child of a drawn and of a helper bone: without this the exporter could not tell them apart.
 */
final class RenderProbe implements LLibraryReader.Probe {
	/** Light and overlay values of a normal draw call; they do not matter, nothing is drawn */
	private static final int LIGHT = 15728880;
	private static final int OVERLAY = 655360;

	private final Object model;
	private final Method render;
	private long baseline;

	private RenderProbe(Object model, Method render) {
		this.model = model;
		this.render = render;
	}

	/** Null when the probe cannot work on this model (no draw method of the expected shape, nothing drawn, or the result looks unreliable) */
	static RenderProbe create(Object model) {
		if (!(model instanceof Model))
			return null;

		try {
			final Method render = Model.class.getMethod("renderToBuffer", PoseStack.class, VertexConsumer.class, int.class, int.class, int.class);
			final RenderProbe probe = new RenderProbe(model, render);

			probe.baseline = probe.count();

			if (probe.baseline <= 0) {
				Extractor.LOGGER.info("Render probe: the model drew no vertices, not used");

				return null;
			}

			// sanity check: with every part hidden nothing may be drawn, else the model draws in a way the probe does not see
			final List<?> all = Reflect.get(model, "boxList") instanceof List<?> list ? list : List.of();
			final boolean[] shown = new boolean[all.size()];

			for (int i = 0; i < shown.length; i++) {
				shown[i] = Reflect.getBool(all.get(i), "showModel", true);
				show(all.get(i), false);
			}

			final long hiddenCount;

			try {
				hiddenCount = probe.count();
			}
			finally {
				for (int i = 0; i < shown.length; i++)
					show(all.get(i), shown[i]);
			}

			if (hiddenCount != 0) {
				Extractor.LOGGER.info("Render probe: {} vertices are drawn even with every part hidden, not used", hiddenCount);

				return null;
			}

			Extractor.LOGGER.info("Render probe: {} vertices drawn, probe used", probe.baseline);

			return probe;
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			Extractor.LOGGER.info("Render probe not available: {}", ex.toString());

			return null;
		}
	}

	@Override
	public boolean isRendered(Object rootPart) {
		final boolean before = Reflect.getBool(rootPart, "showModel", true);

		show(rootPart, false);

		try {
			return count() < baseline;
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			return true;
		}
		finally {
			show(rootPart, before);
		}
	}

	private static void show(Object part, boolean value) {
		final Field field = Reflect.field(part.getClass(), "showModel");

		if (field == null)
			return;

		try {
			field.setBoolean(part, value);
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			// a part that cannot be hidden counts as drawn
		}
	}

	/** Draws the model and counts the vertices; the consumer is a proxy, so no knowledge of the exact method names of the vertex consumer is needed */
	private long count() throws ReflectiveOperationException {
		final long[] vertices = {0};
		final VertexConsumer consumer = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class}, (proxy, method, args) -> {
			if (method.getDeclaringClass() == Object.class) {
				return switch (method.getName()) {
					case "equals" -> proxy == args[0];
					case "hashCode" -> System.identityHashCode(proxy);
					default -> "RenderProbe";
				};
			}

			final String name = method.getName();

			if (name.equals("addVertex") || name.equals("vertex") || name.equals("putBulkData"))
				vertices[0]++;

			final Class<?> type = method.getReturnType();

			if (type.isInstance(proxy))
				return proxy;

			return defaultValue(type);
		});

		render.invoke(model, new PoseStack(), consumer, LIGHT, OVERLAY, -1);

		return vertices[0];
	}

	private static Object defaultValue(Class<?> type) {
		if (!type.isPrimitive() || type == void.class)
			return null;

		if (type == boolean.class)
			return Boolean.FALSE;

		if (type == int.class)
			return 0;

		if (type == long.class)
			return 0L;

		if (type == float.class)
			return 0f;

		if (type == double.class)
			return 0d;

		if (type == short.class)
			return (short) 0;

		if (type == byte.class)
			return (byte) 0;

		return (char) 0;
	}
}

package com.assetsextractor.core;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Small reflection helpers: models of other mods are read by field name, without compiling against those mods */
public final class Reflect {
	private Reflect() {}

	/** The field of that name in the class or one of its superclasses, made accessible; null if there is none */
	public static Field field(Class<?> type, String name) {
		for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
			try {
				final Field field = c.getDeclaredField(name);

				field.setAccessible(true);

				return field;
			}
			catch (NoSuchFieldException ex) {
				// try the superclass
			}
			catch (RuntimeException ex) {
				return null;
			}
		}

		return null;
	}

	public static Object get(Object owner, String name) {
		if (owner == null)
			return null;

		final Field field = field(owner.getClass(), name);

		if (field == null)
			return null;

		try {
			return field.get(owner);
		}
		catch (ReflectiveOperationException | RuntimeException ex) {
			return null;
		}
	}

	public static float getFloat(Object owner, String name, float fallback) {
		return get(owner, name) instanceof Number number ? number.floatValue() : fallback;
	}

	public static int getInt(Object owner, String name, int fallback) {
		return get(owner, name) instanceof Number number ? number.intValue() : fallback;
	}

	public static boolean getBool(Object owner, String name, boolean fallback) {
		return get(owner, name) instanceof Boolean bool ? bool : fallback;
	}

	/** Calls a method without arguments (also a non public one); null when there is no such method or it fails */
	public static Object call(Object owner, String name) {
		if (owner == null)
			return null;

		for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
			try {
				final Method method = c.getDeclaredMethod(name);

				method.setAccessible(true);

				return method.invoke(owner);
			}
			catch (NoSuchMethodException ex) {
				// try the superclass
			}
			catch (ReflectiveOperationException | RuntimeException ex) {
				return null;
			}
		}

		return null;
	}

	/** True when the class itself or one of its superclasses has this simple name */
	public static boolean hasSuperNamed(Class<?> type, String simpleName) {
		for (Class<?> c = type; c != null; c = c.getSuperclass()) {
			if (c.getSimpleName().equals(simpleName))
				return true;
		}

		return false;
	}
}

package com.assetsextractor.core;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** A tiny JSON writer (maps, lists, strings, numbers, booleans, float arrays), so the core needs no library */
public final class Json {
	private Json() {}

	public static String write(Object value) {
		final StringBuilder out = new StringBuilder();

		write(out, value, 0);
		out.append('\n');

		return out.toString();
	}

	/** Numbers are rounded to 4 decimals and written without trailing zeros */
	public static String number(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value))
			return "0";

		final double rounded = Math.round(value * 10000.0) / 10000.0;

		if (rounded == 0)
			return "0";

		return BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString();
	}

	private static void write(StringBuilder out, Object value, int indent) {
		if (value == null)
			out.append("null");
		else if (value instanceof String text)
			string(out, text);
		else if (value instanceof Boolean bool)
			out.append(bool.booleanValue());
		else if (value instanceof Float || value instanceof Double)
			out.append(number(((Number) value).doubleValue()));
		else if (value instanceof Number number)
			out.append(number);
		else if (value instanceof float[] array) {
			out.append('[');

			for (int i = 0; i < array.length; i++) {
				if (i > 0)
					out.append(", ");

				out.append(number(array[i]));
			}

			out.append(']');
		}
		else if (value instanceof Map<?, ?> map) {
			if (map.isEmpty()) {
				out.append("{}");

				return;
			}

			out.append("{\n");

			int i = 0;

			for (Map.Entry<?, ?> entry : map.entrySet()) {
				indent(out, indent + 1);
				string(out, String.valueOf(entry.getKey()));
				out.append(": ");
				write(out, entry.getValue(), indent + 1);

				if (++i < map.size())
					out.append(',');

				out.append('\n');
			}

			indent(out, indent);
			out.append('}');
		}
		else if (value instanceof List<?> list) {
			if (list.isEmpty()) {
				out.append("[]");

				return;
			}

			final boolean scalars = list.stream().allMatch(item -> item instanceof Number || item instanceof String || item instanceof Boolean);

			if (scalars) {
				out.append('[');

				for (int i = 0; i < list.size(); i++) {
					if (i > 0)
						out.append(", ");

					write(out, list.get(i), indent);
				}

				out.append(']');

				return;
			}

			out.append("[\n");

			for (int i = 0; i < list.size(); i++) {
				indent(out, indent + 1);
				write(out, list.get(i), indent + 1);

				if (i + 1 < list.size())
					out.append(',');

				out.append('\n');
			}

			indent(out, indent);
			out.append(']');
		}
		else
			string(out, String.valueOf(value));
	}

	private static void indent(StringBuilder out, int level) {
		for (int i = 0; i < level; i++)
			out.append("  ");
	}

	private static void string(StringBuilder out, String text) {
		out.append('"');

		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);

			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\n' -> out.append("\\n");
				case '\r' -> out.append("\\r");
				case '\t' -> out.append("\\t");
				default -> {
					if (c < 0x20 || c == 0x2028 || c == 0x2029)
						out.append(String.format("\\u%04x", (int) c));
					else
						out.append(c);
				}
			}
		}

		out.append('"');
	}
}

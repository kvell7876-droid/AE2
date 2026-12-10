package com.assetsextractor.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A tiny JSON reader: objects become {@code LinkedHashMap}, arrays {@code ArrayList}, numbers {@code Double}; for the core and its tests, which have no JSON library */
public final class JsonParser {
	private final String text;
	private int pos;

	private JsonParser(String text) {
		this.text = text;
	}

	public static Object parse(String text) {
		final JsonParser parser = new JsonParser(text);
		final Object value = parser.value();

		parser.skip();

		if (parser.pos != text.length())
			throw new IllegalArgumentException("Unexpected text at " + parser.pos);

		return value;
	}

	private void skip() {
		while (pos < text.length() && Character.isWhitespace(text.charAt(pos)))
			pos++;
	}

	private Object value() {
		skip();

		if (pos >= text.length())
			throw new IllegalArgumentException("Unexpected end");

		final char c = text.charAt(pos);

		if (c == '{') {
			pos++;

			final Map<String, Object> map = new LinkedHashMap<>();

			skip();

			if (text.charAt(pos) == '}') {
				pos++;

				return map;
			}

			while (true) {
				skip();

				final String key = string();

				skip();
				expect(':');
				map.put(key, value());
				skip();

				if (text.charAt(pos) == ',') {
					pos++;

					continue;
				}

				expect('}');

				return map;
			}
		}

		if (c == '[') {
			pos++;

			final List<Object> list = new ArrayList<>();

			skip();

			if (text.charAt(pos) == ']') {
				pos++;

				return list;
			}

			while (true) {
				list.add(value());
				skip();

				if (text.charAt(pos) == ',') {
					pos++;

					continue;
				}

				expect(']');

				return list;
			}
		}

		if (c == '"')
			return string();

		if (text.startsWith("true", pos)) {
			pos += 4;

			return Boolean.TRUE;
		}

		if (text.startsWith("false", pos)) {
			pos += 5;

			return Boolean.FALSE;
		}

		if (text.startsWith("null", pos)) {
			pos += 4;

			return null;
		}

		final int start = pos;

		while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0)
			pos++;

		return Double.valueOf(text.substring(start, pos));
	}

	private void expect(char c) {
		if (pos >= text.length() || text.charAt(pos) != c)
			throw new IllegalArgumentException("Expected '" + c + "' at " + pos);

		pos++;
	}

	private String string() {
		expect('"');

		final StringBuilder out = new StringBuilder();

		while (pos < text.length()) {
			final char c = text.charAt(pos++);

			if (c == '"')
				return out.toString();

			if (c == '\\') {
				final char e = text.charAt(pos++);

				switch (e) {
					case 'n' -> out.append('\n');
					case 'r' -> out.append('\r');
					case 't' -> out.append('\t');
					case 'b' -> out.append('\b');
					case 'f' -> out.append('\f');
					case 'u' -> {
						out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
						pos += 4;
					}
					default -> out.append(e);
				}
			}
			else
				out.append(c);
		}

		throw new IllegalArgumentException("Unterminated string");
	}
}

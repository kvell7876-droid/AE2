package com.assetsextractor.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The files of one export, written as a zip that is also a ready resource pack */
public final class ExportBundle {
	private final Map<String, byte[]> files = new LinkedHashMap<>();

	public void add(String path, String text) {
		files.put(path, text.getBytes(StandardCharsets.UTF_8));
	}

	public void add(String path, byte[] data) {
		files.put(path, data);
	}

	public boolean has(String path) {
		return files.containsKey(path);
	}

	public void writeZip(Path target) throws IOException {
		Files.createDirectories(target.getParent());

		try (OutputStream out = Files.newOutputStream(target); ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
			for (Map.Entry<String, byte[]> entry : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				zip.write(entry.getValue());
				zip.closeEntry();
			}
		}
	}
}

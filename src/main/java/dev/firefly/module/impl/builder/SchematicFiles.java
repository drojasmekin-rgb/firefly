package dev.firefly.module.impl.builder;

import dev.firefly.FireflyClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** Imported schematics live in config/firefly/schematics, so the originals can be moved or deleted. */
final class SchematicFiles {
	private static final String EXTENSION = ".litematic";

	private SchematicFiles() {
	}

	private static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("firefly").resolve("schematics");
	}

	static Path path(String name) {
		return folder().resolve(name + EXTENSION);
	}

	static List<String> list() {
		Path folder = folder();
		if (!Files.isDirectory(folder)) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(folder)) {
			List<String> names = new ArrayList<>();
			files.map(file -> file.getFileName().toString())
					.filter(SchematicFiles::isLitematic)
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.forEach(file -> names.add(file.substring(0, file.length() - EXTENSION.length())));
			return names;
		} catch (IOException e) {
			FireflyClient.LOGGER.warn("Couldn't list {}", folder, e);
			return List.of();
		}
	}

	static boolean isLitematic(String fileName) {
		return fileName.toLowerCase(Locale.ROOT).endsWith(EXTENSION);
	}

	/** Opens the system file picker and waits. Returns null if the player cancels. */
	static Path choose() {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer filter = stack.mallocPointer(1);
			filter.put(0, stack.UTF8("*" + EXTENSION));
			String chosen = TinyFileDialogs.tinyfd_openFileDialog("Import a litematic", null, filter,
					"Litematica schematics", false);
			return chosen == null ? null : Path.of(chosen);
		}
	}

	/** Copies a file in, once it has been read successfully, and returns the name it's listed under. */
	static Schematic importFile(Path source) throws IOException {
		String fileName = source.getFileName().toString();
		if (!isLitematic(fileName)) {
			throw new IOException("Pick a file ending in .litematic");
		}
		String base = fileName.substring(0, fileName.length() - EXTENSION.length());
		String name = base;
		for (int copy = 2; Files.exists(path(name)) && Files.mismatch(source, path(name)) != -1L; copy++) {
			name = base + " (" + copy + ")";
		}
		Schematic schematic = LitematicReader.read(source, name);
		if (!Files.exists(path(name))) {
			Files.createDirectories(folder());
			Files.copy(source, path(name));
		}
		return schematic;
	}
}

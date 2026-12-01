package com.zacmods.multitool;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

/** Settings, stored in config/multitool.json. */
public final class MultitoolConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static MultitoolConfig instance = new MultitoolConfig();

	/**
	 * When on, a stored tool is never allowed to break: at 1 durability it is put away
	 * and skipped until you repair it.
	 */
	public boolean protectToolsFromBreaking = true;

	/** When on, the multitool turns into your sword (or axe) when you look at a mob. */
	public boolean switchToWeaponForMobs = true;

	public static MultitoolConfig get() {
		return instance;
	}

	public static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("zacs_multitool.json");

		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				MultitoolConfig loaded = GSON.fromJson(reader, MultitoolConfig.class);

				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				MultitoolMod.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}

		// Write the file back so new options show up for the player to edit.
		try {
			Files.createDirectories(file.getParent());

			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			MultitoolMod.LOGGER.warn("Could not write {}", file, e);
		}
	}
}

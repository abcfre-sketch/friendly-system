package com.example.claudecredits;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Settings, stored in config/claude-credits/config.json (created on first launch).
 * Chances are between 0.0 and 1.0 (0.25 = 25%).
 */
public final class KitConfig {
    /** Chance that each of the 36 inventory slots stays empty. */
    public double emptySlotChance = 0.25;
    /** Chance that each armor slot stays empty. */
    public double emptyArmorChance = 0.50;
    /** Chance that the offhand stays empty. */
    public double emptyOffhandChance = 0.50;
    /** Chance an enchantable item gets an enchantment; it re-rolls this after each success until a roll fails. */
    public double enchantChance = 0.25;
    /** Include the [unobtainables] section of loot_table.txt (spawn eggs, barrier, command block...). */
    public boolean includeUnobtainables = true;
    /** Reset health, hunger, effects, fire and air whenever a kit is rolled. */
    public boolean resetPlayer = true;
    /** Also switch the player to survival mode when a kit is rolled (only if resetPlayer is true). */
    public boolean setSurvivalMode = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static KitConfig current = new KitConfig();

    public static KitConfig get() {
        return current;
    }

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("claude-credits");
    }

    public static void load() {
        Path file = dir().resolve("config.json");
        KitConfig loaded = new KitConfig();
        boolean writeBack = true;
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file)) {
                KitConfig parsed = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), KitConfig.class);
                if (parsed != null) loaded = parsed;
            }
        } catch (Exception e) {
            ClaudeCredits.LOGGER.warn("[randomkit] Could not read config.json, using defaults (file left untouched): {}", e.toString());
            writeBack = false;
        }

        loaded.emptySlotChance = clamp(loaded.emptySlotChance);
        loaded.emptyArmorChance = clamp(loaded.emptyArmorChance);
        loaded.emptyOffhandChance = clamp(loaded.emptyOffhandChance);
        loaded.enchantChance = clamp(loaded.enchantChance);
        current = loaded;

        if (writeBack) {
            try {
                // Rewrite so new options always show up in the file.
                Files.writeString(file, GSON.toJson(loaded), StandardCharsets.UTF_8);
            } catch (Exception e) {
                ClaudeCredits.LOGGER.warn("[randomkit] Could not write config.json: {}", e.toString());
            }
        }
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}

package com.example.claudecredits;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Reads loot_table.txt, matches the names to real items, and rolls random stacks. */
public final class LootTable {
    private static final String[] COLORS = {
            "White", "Orange", "Magenta", "Light Blue", "Yellow", "Lime", "Pink", "Gray",
            "Light Gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black"
    };

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** One line of the loot table. Usually 1 item; "Music Disc" or "Wool" can map to several. */
    private record Entry(String label, List<Item> items) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final Map<String, List<Item>> BY_NAME = new HashMap<>();
    private static final Map<String, Item> BY_ID = new HashMap<>();
    private static final Map<EquipmentSlot, List<Item>> ARMOR_ITEMS = new EnumMap<>(EquipmentSlot.class);
    private static final List<RegistryEntry<Potion>> POTIONS = new ArrayList<>();

    private LootTable() {}

    public static int size() {
        return ENTRIES.size();
    }

    public static void load() {
        ENTRIES.clear();
        BY_NAME.clear();
        BY_ID.clear();
        ARMOR_ITEMS.clear();
        POTIONS.clear();

        // Index every item by its English name and by its registry id.
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            BY_ID.put(Registries.ITEM.getId(item).getPath(), item);
            try {
                String name = item.getName().getString().toLowerCase(Locale.ROOT);
                BY_NAME.computeIfAbsent(name, k -> new ArrayList<>()).add(item);
            } catch (Exception ignored) {
                // some items may not have a readable name; the id lookup still covers them
            }
        }

        // Potion types that actually have an effect (no plain water / mundane / awkward).
        Registries.POTION.streamEntries()
                .filter(e -> !e.value().getEffects().isEmpty())
                .forEach(POTIONS::add);

        Map<String, List<String>> sections = readSections();
        List<String> unmatched = new ArrayList<>();

        for (String name : sections.getOrDefault("items", List.of())) {
            addPlain(name, unmatched);
        }
        if (KitConfig.get().includeUnobtainables) {
            for (String name : sections.getOrDefault("unobtainables", List.of())) {
                addPlain(name, unmatched);
            }
        }
        for (String base : sections.getOrDefault("colored", List.of())) {
            List<Item> all = new ArrayList<>();
            for (String color : COLORS) {
                all.addAll(resolve(color + " " + base));
            }
            if (all.isEmpty()) unmatched.add(base + " (all colors)");
            else ENTRIES.add(new Entry(base, all));
        }

        buildArmorIndex();

        ClaudeCredits.LOGGER.info("[randomkit] Loot table ready: {} entries.", ENTRIES.size());
        if (!unmatched.isEmpty()) {
            ClaudeCredits.LOGGER.warn("[randomkit] {} names matched no item in this Minecraft version and were skipped: {}",
                    unmatched.size(), unmatched);
        }
    }

    private static void buildArmorIndex() {
        Map<EquipmentSlot, LinkedHashSet<Item>> found = new EnumMap<>(EquipmentSlot.class);
        for (Entry entry : ENTRIES) {
            for (Item item : entry.items()) {
                EquippableComponent equippable = item.getDefaultStack().get(DataComponentTypes.EQUIPPABLE);
                if (equippable == null) continue;
                for (EquipmentSlot slot : ARMOR_SLOTS) {
                    if (equippable.slot() == slot) {
                        found.computeIfAbsent(slot, k -> new LinkedHashSet<>()).add(item);
                    }
                }
            }
        }
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ARMOR_ITEMS.put(slot, new ArrayList<>(found.getOrDefault(slot, new LinkedHashSet<>())));
        }
    }

    /** Rolls a random wearable item for one armor slot, using only items from the loot table. */
    public static ItemStack rollArmor(EquipmentSlot slot) {
        List<Item> options = ARMOR_ITEMS.getOrDefault(slot, List.of());
        if (options.isEmpty()) return ItemStack.EMPTY;
        return new ItemStack(options.get(ThreadLocalRandom.current().nextInt(options.size())));
    }

    private static void addPlain(String name, List<String> unmatched) {
        List<Item> items = resolve(name);
        if (items.isEmpty()) unmatched.add(name);
        else ENTRIES.add(new Entry(name, items));
    }

    private static List<Item> resolve(String name) {
        String key = name.toLowerCase(Locale.ROOT).trim();
        List<Item> byName = BY_NAME.get(key);
        if (byName != null) return byName;
        Item byId = BY_ID.get(key.replace("'", "").replace(' ', '_'));
        return byId != null ? List.of(byId) : List.of();
    }

    /**
     * Reads config/claude-credits/loot_table.txt (copied from the mod on first launch,
     * so you can edit it without rebuilding). Falls back to the copy inside the jar.
     */
    private static Map<String, List<String>> readSections() {
        Path file = KitConfig.dir().resolve("loot_table.txt");
        try {
            Files.createDirectories(file.getParent());
            if (Files.notExists(file)) {
                try (InputStream in = LootTable.class.getResourceAsStream("/loot_table.txt")) {
                    if (in != null) Files.copy(in, file);
                }
            }
            if (Files.exists(file)) {
                try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    return parse(reader);
                }
            }
        } catch (Exception e) {
            ClaudeCredits.LOGGER.warn("[randomkit] Could not use the config loot_table.txt, using the built-in one: {}", e.toString());
        }

        try (InputStream in = LootTable.class.getResourceAsStream("/loot_table.txt")) {
            if (in != null) {
                return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (Exception e) {
            ClaudeCredits.LOGGER.error("[randomkit] Could not read the built-in loot_table.txt", e);
        }
        return Map.of();
    }

    private static Map<String, List<String>> parse(BufferedReader reader) throws IOException {
        Map<String, StringBuilder> raw = new LinkedHashMap<>();
        String section = null;
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1).toLowerCase(Locale.ROOT);
                raw.putIfAbsent(section, new StringBuilder());
            } else if (section != null) {
                raw.get(section).append(line).append(' ');
            }
        }

        Map<String, List<String>> result = new HashMap<>();
        for (Map.Entry<String, StringBuilder> e : raw.entrySet()) {
            List<String> names = new ArrayList<>();
            for (String part : e.getValue().toString().split(",")) {
                String n = part.trim();
                if (!n.isEmpty()) names.add(n);
            }
            result.put(e.getKey(), names);
        }
        return result;
    }

    /** Rolls one random item with a random amount between 1 and its normal stack size. */
    public static ItemStack roll() {
        if (ENTRIES.isEmpty()) return ItemStack.EMPTY;
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        Entry entry = ENTRIES.get(rng.nextInt(ENTRIES.size()));
        Item item = entry.items().get(rng.nextInt(entry.items().size()));

        int max = Math.max(1, item.getDefaultStack().getMaxCount());
        int count = 1 + rng.nextInt(max);

        ItemStack stack;
        if (!POTIONS.isEmpty() && (item == Items.POTION || item == Items.SPLASH_POTION
                || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW)) {
            // Potions and tipped arrows get a random potion type that has an effect.
            stack = PotionContentsComponent.createStack(item, POTIONS.get(rng.nextInt(POTIONS.size())));
        } else {
            stack = new ItemStack(item);
        }
        stack.setCount(Math.min(count, Math.max(1, stack.getMaxCount())));
        return stack;
    }
}

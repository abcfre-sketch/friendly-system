package com.example.claudecredits;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Randomly enchants items: enchantChance (default 25%), re-rolled after each success until a roll fails. */
public final class Enchanter {
    private static MinecraftServer server;

    private Enchanter() {}

    public static void setServer(MinecraftServer newServer) {
        server = newServer;
    }

    public static void maybeEnchant(ItemStack stack) {
        if (server == null || stack.isEmpty()) return;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Registry<Enchantment> registry = server.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        List<RegistryEntry.Reference<Enchantment>> all = registry.streamEntries().toList();

        // Enchanted books are containers for enchantments, so they always get at least one.
        boolean isBook = stack.isOf(Items.ENCHANTED_BOOK);
        boolean forced = isBook;

        List<RegistryEntry<Enchantment>> chosen = new ArrayList<>();
        Map<RegistryEntry<Enchantment>, Integer> levels = new HashMap<>();

        while (forced || rng.nextDouble() < KitConfig.get().enchantChance) {
            forced = false;

            List<RegistryEntry<Enchantment>> options = new ArrayList<>();
            for (RegistryEntry.Reference<Enchantment> entry : all) {
                if (chosen.contains(entry)) continue;
                if (!isBook && !entry.value().isAcceptableItem(stack)) continue;
                boolean compatible = true;
                for (RegistryEntry<Enchantment> existing : chosen) {
                    if (!Enchantment.canBeCombined(entry, existing)) {
                        compatible = false;
                        break;
                    }
                }
                if (compatible) options.add(entry);
            }
            if (options.isEmpty()) break; // nothing (more) can be applied

            RegistryEntry<Enchantment> pick = options.get(rng.nextInt(options.size()));
            int level = 1 + rng.nextInt(Math.max(1, pick.value().getMaxLevel()));
            chosen.add(pick);
            levels.put(pick, level);
        }

        if (chosen.isEmpty()) return;
        EnchantmentHelper.apply(stack, builder -> {
            for (RegistryEntry<Enchantment> enchantment : chosen) {
                builder.set(enchantment, levels.get(enchantment));
            }
        });
    }
}

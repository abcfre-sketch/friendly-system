package com.example.claudecredits;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.GameMode;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class RandomKit {
    /** Hotbar (9) + main inventory (27). */
    private static final int MAIN_SLOTS = 36;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** A rolled kit. Generate it once and apply it to as many players as you like. */
    public static final class Kit {
        private final ItemStack[] main = new ItemStack[MAIN_SLOTS];
        private final Map<EquipmentSlot, ItemStack> gear = new EnumMap<>(EquipmentSlot.class);

        private Kit() {
            Arrays.fill(main, ItemStack.EMPTY);
        }
    }

    private RandomKit() {}

    /** Rolls a brand new kit using the chances from config.json. */
    public static Kit generate() {
        KitConfig config = KitConfig.get();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Kit kit = new Kit();

        // Inventory + hotbar
        for (int slot = 0; slot < MAIN_SLOTS; slot++) {
            if (rng.nextDouble() < config.emptySlotChance) continue;
            ItemStack stack = LootTable.roll();
            Enchanter.maybeEnchant(stack);
            kit.main[slot] = stack;
        }

        // Armor: only wearable items from the loot table that fit the slot
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (rng.nextDouble() < config.emptyArmorChance) continue;
            ItemStack armor = LootTable.rollArmor(slot);
            Enchanter.maybeEnchant(armor);
            kit.gear.put(slot, armor);
        }

        // Offhand: any item from the loot table
        if (rng.nextDouble() >= config.emptyOffhandChance) {
            ItemStack offhand = LootTable.roll();
            Enchanter.maybeEnchant(offhand);
            kit.gear.put(EquipmentSlot.OFFHAND, offhand);
        }
        return kit;
    }

    /** Gives one player their own freshly rolled kit. */
    public static void give(ServerPlayerEntity player) {
        apply(player, generate());
    }

    /** Resets the player (if enabled in the config) and gives them a copy of the kit. */
    public static void apply(ServerPlayerEntity player, Kit kit) {
        if (KitConfig.get().resetPlayer) {
            resetPlayer(player);
        }

        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        for (int slot = 0; slot < MAIN_SLOTS; slot++) {
            inventory.setStack(slot, kit.main[slot].copy());
        }
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            player.equipStack(slot, kit.gear.getOrDefault(slot, ItemStack.EMPTY).copy());
        }
        player.equipStack(EquipmentSlot.OFFHAND, kit.gear.getOrDefault(EquipmentSlot.OFFHAND, ItemStack.EMPTY).copy());

        player.playerScreenHandler.sendContentUpdates();
    }

    /** Full health, full hunger, no effects, no fire, full air, and (optionally) survival mode. */
    private static void resetPlayer(ServerPlayerEntity player) {
        player.clearStatusEffects();
        player.extinguish();
        player.setAbsorptionAmount(0.0f);
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        player.getHungerManager().setSaturationLevel(5.0f);
        player.setAir(player.getMaxAir());
        if (KitConfig.get().setSurvivalMode) {
            player.changeGameMode(GameMode.SURVIVAL);
        }
    }
}

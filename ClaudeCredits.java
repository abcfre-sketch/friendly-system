package com.example.claudecredits;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;

public class ClaudeCredits implements ModInitializer {
    public static final String MOD_ID = "claude-credits";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        KitConfig.load();
        LootTable.load();

        // The enchanter needs the server to look up enchantments.
        ServerLifecycleEvents.SERVER_STARTED.register(Enchanter::setServer);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Enchanter.setServer(null));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // /credits
            dispatcher.register(CommandManager.literal("credits")
                    .executes(context -> {
                        context.getSource().sendFeedback(() ->
                                Text.literal("=== Credits ===").formatted(Formatting.GOLD, Formatting.BOLD), false);
                        context.getSource().sendFeedback(() ->
                                Text.literal("This mod is Claude generated.").formatted(Formatting.AQUA), false);
                        context.getSource().sendFeedback(() ->
                                Text.literal("Made with Claude by Anthropic.").formatted(Formatting.GRAY, Formatting.ITALIC), false);
                        return 1;
                    }));

            // /randomkit                    -> a random kit for yourself
            // /randomkit <targets>          -> each target gets their OWN random kit
            // /randomkit <targets> same     -> everyone gets the SAME random kit
            // /randomkit reload             -> reload config.json and loot_table.txt
            dispatcher.register(CommandManager.literal("randomkit")
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        RandomKit.give(player);
                        context.getSource().sendFeedback(() ->
                                Text.literal("Random kit equipped!").formatted(Formatting.GREEN), false);
                        return 1;
                    })
                    .then(CommandManager.literal("reload")
                            .executes(context -> {
                                KitConfig.load();
                                LootTable.load();
                                context.getSource().sendFeedback(() ->
                                        Text.literal("Reloaded config and loot table (" + LootTable.size() + " entries).")
                                                .formatted(Formatting.YELLOW), false);
                                return 1;
                            }))
                    .then(CommandManager.argument("targets", EntityArgumentType.players())
                            .executes(context -> {
                                Collection<ServerPlayerEntity> targets =
                                        EntityArgumentType.getPlayers(context, "targets");
                                for (ServerPlayerEntity target : targets) {
                                    RandomKit.give(target);
                                    target.sendMessage(Text.literal("You got a random kit!").formatted(Formatting.GREEN), false);
                                }
                                int count = targets.size();
                                context.getSource().sendFeedback(() ->
                                        Text.literal("Gave a random kit to " + count + " player(s).").formatted(Formatting.GREEN), false);
                                return count;
                            })
                            .then(CommandManager.literal("same")
                                    .executes(context -> {
                                        Collection<ServerPlayerEntity> targets =
                                                EntityArgumentType.getPlayers(context, "targets");
                                        RandomKit.Kit kit = RandomKit.generate();
                                        for (ServerPlayerEntity target : targets) {
                                            RandomKit.apply(target, kit);
                                            target.sendMessage(Text.literal("You got the shared random kit!").formatted(Formatting.GREEN), false);
                                        }
                                        int count = targets.size();
                                        context.getSource().sendFeedback(() ->
                                                Text.literal("Gave the same random kit to " + count + " player(s).").formatted(Formatting.GREEN), false);
                                        return count;
                                    }))));
        });

        LOGGER.info("Claude Credits loaded - try /credits and /randomkit in game!");
    }
}

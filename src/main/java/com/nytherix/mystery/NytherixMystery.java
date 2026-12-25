package com.nytherix.mystery;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NytherixMystery implements ModInitializer {
    public static final String MOD_ID = "nytherix_mystery";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Nytherix Mystery 0.1.0 initialized. Round engine is under development.");

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("nm")
                .then(CommandManager.literal("status")
                    .executes(context -> {
                        context.getSource().sendFeedback(
                            () -> Text.literal("Nytherix Mystery 0.1.0 | Christmas maps: planned | Player-style bots: planned"),
                            false
                        );
                        return Command.SINGLE_SUCCESS;
                    }))
                .then(CommandManager.literal("start")
                    .executes(context -> {
                        context.getSource().sendError(Text.literal("The round engine is not implemented in this build yet."));
                        return 0;
                    }))
                .then(CommandManager.literal("stop")
                    .executes(context -> {
                        context.getSource().sendError(Text.literal("No active round. Round control is under development."));
                        return 0;
                    }))
            )
        );
    }
}

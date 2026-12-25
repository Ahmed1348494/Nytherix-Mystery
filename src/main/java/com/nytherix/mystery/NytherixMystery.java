package com.nytherix.mystery;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NytherixMystery implements ModInitializer {
    public static final String MOD_ID = "nytherix_mystery";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static int secondsLeft = 0;
    private static int tickCounter = 0;
    private static boolean roundActive = false;
    private static final String[] BOT_NAMES = {"Alex_Pro", "ShadowFox", "NoahCraft", "PixelNinja", "EnderWolf", "BuilderMax"};

    @Override
    public void onInitialize() {
        LOGGER.info("Nytherix Mystery initialized.");
        ServerTickEvents.END_SERVER_TICK.register(NytherixMystery::tickRound);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("nm")
                .then(CommandManager.literal("status").executes(context -> {
                    context.getSource().sendFeedback(() -> Text.literal(roundActive
                        ? "Nytherix Mystery | Round active | " + secondsLeft + " seconds left"
                        : "Nytherix Mystery 0.2.0 | Ready | Use /nm start"), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("start").executes(context -> {
                    if (roundActive) {
                        context.getSource().sendError(Text.literal("A round is already running."));
                        return 0;
                    }
                    ServerWorld world = context.getSource().getWorld();
                    BlockPos origin = BlockPos.ofFloored(context.getSource().getPosition());
                    spawnBots(world, origin);
                    roundActive = true;
                    secondsLeft = 180;
                    tickCounter = 0;
                    context.getSource().sendFeedback(() -> Text.literal("Nytherix Mystery | Round started! Six named NPCs have joined. Round length: 3 minutes."), true);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("stop").executes(context -> {
                    if (!roundActive) {
                        context.getSource().sendError(Text.literal("There is no active round."));
                        return 0;
                    }
                    roundActive = false;
                    secondsLeft = 0;
                    context.getSource().getServer().getPlayerManager().broadcast(Text.literal("Nytherix Mystery | Round stopped."), false);
                    return Command.SINGLE_SUCCESS;
                }))
            )
        );
    }

    private static void spawnBots(ServerWorld world, BlockPos origin) {
        for (int i = 0; i < BOT_NAMES.length; i++) {
            int dx = (i % 3) * 2 - 2;
            int dz = (i / 3) * 3 + 2;
            VillagerEntity bot = EntityType.VILLAGER.spawn(world, origin.add(dx, 0, dz), SpawnReason.COMMAND);
            if (bot != null) {
                bot.setCustomName(Text.literal(BOT_NAMES[i]));
                bot.setCustomNameVisible(true);
                bot.setPersistent();
            }
        }
    }

    private static void tickRound(MinecraftServer server) {
        if (!roundActive) return;
        tickCounter++;
        if (tickCounter < 20) return;
        tickCounter = 0;
        secondsLeft--;
        if (secondsLeft == 120 || secondsLeft == 60 || secondsLeft == 30 || secondsLeft == 10) {
            server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | " + secondsLeft + " seconds remaining!"), false);
        }
        if (secondsLeft <= 0) {
            roundActive = false;
            server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | Time is up! Round complete."), false);
        }
    }
}

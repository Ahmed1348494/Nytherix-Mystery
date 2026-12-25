package com.nytherix.mystery;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class NytherixMystery implements ModInitializer {
    public static final String MOD_ID = "nytherix_mystery";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static int secondsLeft = 0;
    private static int tickCounter = 0;
    private static boolean roundActive = false;
    private static BlockPos lobbyPos = null;
    private static ServerWorld lobbyWorld = null;
    private static final Set<UUID> taggedPlayers = new HashSet<>();
    private enum Role { KILLER, DETECTIVE, INNOCENT }
    private static final Map<UUID, Role> playerRoles = new HashMap<>();
    private static final String[] BOT_NAMES = {"Alex_Pro", "ShadowFox", "NoahCraft", "PixelNinja", "EnderWolf", "BuilderMax"};

    @Override
    public void onInitialize() {
        LOGGER.info("Nytherix Mystery initialized.");
        ServerTickEvents.END_SERVER_TICK.register(NytherixMystery::tickRound);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("nm")
                .then(CommandManager.literal("status").executes(context -> {
                    context.getSource().sendFeedback(() -> Text.literal(roundActive
                        ? "Nytherix Mystery | Round active | " + secondsLeft + " seconds left | Tagged: " + taggedPlayers.size()
                        : "Nytherix Mystery 0.3.0 | Ready | Use /nm start"), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("lobby")
                    .then(CommandManager.literal("set").executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) {
                            context.getSource().sendError(Text.literal("Only a player can set the lobby."));
                            return 0;
                        }
                        lobbyPos = player.getBlockPos();
                        lobbyWorld = context.getSource().getWorld();
                        context.getSource().sendFeedback(() -> Text.literal("Nytherix Mystery | Lobby location saved at " + lobbyPos.toShortString()), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(CommandManager.literal("join").executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) {
                            context.getSource().sendError(Text.literal("Only a player can join the lobby."));
                            return 0;
                        }
                        if (lobbyPos == null || lobbyWorld == null) {
                            context.getSource().sendError(Text.literal("Lobby is not set. Ask an admin to use /nm lobby set."));
                            return 0;
                        }
                        player.teleport(lobbyWorld, lobbyPos.getX() + 0.5, lobbyPos.getY() + 1.0, lobbyPos.getZ() + 0.5, java.util.Set.of(), player.getYaw(), player.getPitch(), false);
                        player.sendMessage(Text.literal("Nytherix Mystery | Welcome to the lobby! Wait for the next round."), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                )
                .then(CommandManager.literal("role").executes(context -> {
                    if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) {
                        context.getSource().sendError(Text.literal("This command can only be used by a player."));
                        return 0;
                    }
                    Role role = playerRoles.get(player.getUuid());
                    player.sendMessage(Text.literal(role == null
                        ? "Nytherix Mystery | You do not have an assigned role."
                        : "Nytherix Mystery | Your role: " + role.name()), false);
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
                    taggedPlayers.clear();
                    assignPlayerRoles(context.getSource().getServer());
                    roundActive = true;
                    secondsLeft = 180;
                    tickCounter = 0;
                    context.getSource().sendFeedback(() -> Text.literal("Nytherix Mystery | Round started! Six roaming NPC taggers joined. Stay away from them for 3 minutes!"), true);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("stop").executes(context -> {
                    if (!roundActive) {
                        context.getSource().sendError(Text.literal("There is no active round."));
                        return 0;
                    }
                    roundActive = false;
                    secondsLeft = 0;
                    taggedPlayers.clear();
                    playerRoles.clear();
                    context.getSource().getServer().getPlayerManager().broadcast(Text.literal("Nytherix Mystery | Round stopped."), false);
                    return Command.SINGLE_SUCCESS;
                }))
            )
        );
    }

    private static void assignPlayerRoles(MinecraftServer server) {
        playerRoles.clear();
        List<ServerPlayerEntity> players = new ArrayList<>(server.getPlayerManager().getPlayerList());
        Collections.shuffle(players);
        if (players.isEmpty()) return;

        if (players.size() >= 2) {
            playerRoles.put(players.get(0).getUuid(), Role.KILLER);
            playerRoles.put(players.get(1).getUuid(), Role.DETECTIVE);
            for (int i = 2; i < players.size(); i++) {
                playerRoles.put(players.get(i).getUuid(), Role.INNOCENT);
            }
        } else {
            // Solo testing: the human player is the detective while NPCs act as chasers.
            playerRoles.put(players.get(0).getUuid(), Role.DETECTIVE);
        }

        for (ServerPlayerEntity player : players) {
            Role role = playerRoles.get(player.getUuid());
            player.sendMessage(Text.literal("Nytherix Mystery | Your role: " + role.name()), false);
            if (role == Role.KILLER) {
                player.getInventory().insertStack(new ItemStack(Items.STONE_SWORD));
                player.sendMessage(Text.literal("Your role item: Stone Sword. Use normal Minecraft controls."), false);
            } else if (role == Role.DETECTIVE) {
                player.getInventory().insertStack(new ItemStack(Items.BOW));
                player.getInventory().insertStack(new ItemStack(Items.ARROW, 8));
                player.sendMessage(Text.literal("Your role items: Bow and 8 arrows. Use normal Minecraft controls."), false);
            } else {
                player.getInventory().insertStack(new ItemStack(Items.COMPASS));
                player.sendMessage(Text.literal("Your role item: Compass. Stay alert and survive!"), false);
            }
        }
        server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | Roles have been assigned. Find clues and survive!"), false);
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

    private static boolean isOurBot(VillagerEntity villager) {
        return villager.getCustomName() != null && Arrays.asList(BOT_NAMES).contains(villager.getCustomName().getString());
    }

    private static void tickRound(MinecraftServer server) {
        if (!roundActive) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (taggedPlayers.contains(player.getUuid())) continue;
            for (ServerWorld world : server.getWorlds()) {
                if (!world.getPlayers().contains(player)) continue;
                for (VillagerEntity bot : world.getEntitiesByType(EntityType.VILLAGER, player.getBoundingBox().expand(32.0), NytherixMystery::isOurBot)) {
                    bot.getNavigation().startMovingTo(player, 0.9);
                    if (bot.squaredDistanceTo(player) <= 2.25) {
                        taggedPlayers.add(player.getUuid());
                        player.sendMessage(Text.literal("You were tagged! Wait for the next round."), false);
                        server.getPlayerManager().broadcast(Text.literal(player.getName().getString() + " was tagged by a roaming bot!"), false);
                        break;
                    }
                }
                break;
            }
        }

        tickCounter++;
        if (tickCounter < 20) return;
        tickCounter = 0;
        secondsLeft--;
        if (secondsLeft == 120 || secondsLeft == 60 || secondsLeft == 30 || secondsLeft == 10) {
            server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | " + secondsLeft + " seconds remaining!"), false);
        }
        int onlinePlayers = server.getPlayerManager().getPlayerList().size();
        if (onlinePlayers > 0 && taggedPlayers.size() >= onlinePlayers) {
            roundActive = false;
            playerRoles.clear();
            server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | All players were tagged! The bots win."), false);
        } else if (secondsLeft <= 0) {
            roundActive = false;
            playerRoles.clear();
            server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | Time is up! The runners win."), false);
        }
    }
}

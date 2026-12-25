package com.nytherix.mystery;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.command.permission.Permission;
import net.minecraft.command.permission.PermissionLevel;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class NytherixMystery implements ModInitializer {
    public static final String MOD_ID = "nytherix_mystery";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int MIN_PLAYERS = 2;
    private static final int COUNTDOWN_SECONDS = 15;
    private static final int ROUND_SECONDS = 180;
    private static final Set<UUID> waitingPlayers = new LinkedHashSet<>();
    private static final Set<UUID> taggedPlayers = new HashSet<>();
    private static final Map<UUID, Role> playerRoles = new HashMap<>();
    private static final Map<UUID, net.minecraft.world.GameMode> previousGameModes = new HashMap<>();
    private static final String[] BOT_NAMES = {
        "Alex_Pro", "ShadowFox", "NoahCraft", "PixelNinja", "EnderWolf", "BuilderMax"
    };

    private static MinecraftServer currentServer;
    private static int tickCounter = 0;
    private static int secondsLeft = 0;
    private static int countdown = -1;
    private static boolean roundActive = false;
    private static BlockPos lobbyPos;
    private static ServerWorld lobbyWorld;
    private static BlockPos arenaPos;
    private static ServerWorld arenaWorld;

    private enum Role { KILLER, DETECTIVE, INNOCENT }

    @Override
    public void onInitialize() {
        LOGGER.info("Nytherix Mystery initialized.");
        ServerTickEvents.END_SERVER_TICK.register(NytherixMystery::tick);
        // Round eliminations use proximity tagging; player damage is disabled during a round.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
            !(roundActive && entity instanceof ServerPlayerEntity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayerEntity player && roundActive) {
                if (currentServer != null) checkRoundWinner(currentServer);
            }
        });
        // Remove disconnected players from queues and round state immediately.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            UUID playerId = player.getUuid();
            waitingPlayers.remove(playerId);
            taggedPlayers.remove(playerId);
            previousGameModes.remove(playerId);
            playerRoles.remove(playerId);
            if (roundActive) checkRoundWinner(server);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(NytherixMystery::loadLocations);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            // Restore connected players and clear round entities if the server shuts down mid-round.
            if (roundActive) finishRound(server, "Server is shutting down. Round safely closed.");
            saveLocations(server);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("nm")
                .then(CommandManager.literal("status").executes(context -> {
                    String state = roundActive
                        ? "Round active | " + secondsLeft + " seconds left"
                        : "Waiting players: " + waitingPlayers.size() + " | Countdown: " +
                            (countdown < 0 ? "off" : countdown + " seconds");
                    context.getSource().sendFeedback(() -> Text.literal("Nytherix Mystery 0.8.3 | " + state), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("lobby")
                    .then(CommandManager.literal("set").requires(source -> source.getPermissions().hasPermission(new Permission.Level(PermissionLevel.ADMINS))).executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) {
                            context.getSource().sendError(Text.literal("Only a player can set the lobby."));
                            return 0;
                        }
                        lobbyPos = player.getBlockPos();
                        lobbyWorld = findPlayerWorld(player, context.getSource().getServer());
                        saveLocations(context.getSource().getServer());
                        player.sendMessage(Text.literal("Nytherix Mystery | Lobby location saved."), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(CommandManager.literal("join").executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) return 0;
                        if (lobbyPos == null || lobbyWorld == null) {
                            player.sendMessage(Text.literal("Lobby is not set. Ask an admin to use /nm lobby set."), false);
                            return 0;
                        }
                        if (roundActive) {
                            player.sendMessage(Text.literal("A round is active. Join after it ends."), false);
                            return 0;
                        }
                        teleport(player, lobbyWorld, lobbyPos);
                        waitingPlayers.add(player.getUuid());
                        player.sendMessage(Text.literal("You joined the queue. Waiting players: " + waitingPlayers.size()), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                )
                .then(CommandManager.literal("arena").then(CommandManager.literal("set").requires(source -> source.getPermissions().hasPermission(new Permission.Level(PermissionLevel.ADMINS))).executes(context -> {
                    if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) return 0;
                    arenaPos = player.getBlockPos();
                    arenaWorld = findPlayerWorld(player, context.getSource().getServer());
                    saveLocations(context.getSource().getServer());
                    player.sendMessage(Text.literal("Nytherix Mystery | Arena spawn saved."), false);
                    return Command.SINGLE_SUCCESS;
                })))
                .then(CommandManager.literal("queue")
                    .then(CommandManager.literal("join").executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) return 0;
                        if (roundActive) {
                            player.sendMessage(Text.literal("A round is already active."), false);
                            return 0;
                        }
                        waitingPlayers.add(player.getUuid());
                        player.sendMessage(Text.literal("You joined the next-round queue."), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(CommandManager.literal("leave").executes(context -> {
                        if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) return 0;
                        waitingPlayers.remove(player.getUuid());
                        player.sendMessage(Text.literal("You left the queue."), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                )
                .then(CommandManager.literal("role").executes(context -> {
                    if (!(context.getSource().getEntity() instanceof ServerPlayerEntity player)) return 0;
                    Role role = playerRoles.get(player.getUuid());
                    player.sendMessage(Text.literal(role == null
                        ? "Nytherix Mystery | No role assigned."
                        : "Nytherix Mystery | Your role: " + role.name()), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("start").requires(source -> source.getPermissions().hasPermission(new Permission.Level(PermissionLevel.ADMINS))).executes(context -> {
                    if (roundActive) {
                        context.getSource().sendError(Text.literal("A round is already running."));
                        return 0;
                    }
                    for (ServerPlayerEntity player : context.getSource().getServer().getPlayerManager().getPlayerList()) {
                        waitingPlayers.add(player.getUuid());
                    }
                    startRound(context.getSource().getServer());
                    return Command.SINGLE_SUCCESS;
                }))
                .then(CommandManager.literal("stop").requires(source -> source.getPermissions().hasPermission(new Permission.Level(PermissionLevel.ADMINS))).executes(context -> {
                    if (!roundActive) {
                        context.getSource().sendError(Text.literal("There is no active round."));
                        return 0;
                    }
                    finishRound(context.getSource().getServer(), "Round stopped by an admin.");
                    return Command.SINGLE_SUCCESS;
                }))
            )
        );
    }


    private static Path locationsFile(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve("nytherix-mystery.properties");
    }

    private static void saveLocations(MinecraftServer server) {
        Properties properties = new Properties();
        if (lobbyPos != null && lobbyWorld != null) {
            properties.setProperty("lobby.dimension", lobbyWorld.getRegistryKey().getValue().toString());
            properties.setProperty("lobby.pos", lobbyPos.getX() + "," + lobbyPos.getY() + "," + lobbyPos.getZ());
        }
        if (arenaPos != null && arenaWorld != null) {
            properties.setProperty("arena.dimension", arenaWorld.getRegistryKey().getValue().toString());
            properties.setProperty("arena.pos", arenaPos.getX() + "," + arenaPos.getY() + "," + arenaPos.getZ());
        }
        try {
            Path file = locationsFile(server);
            Files.createDirectories(file.getParent());
            try (OutputStream output = Files.newOutputStream(file)) {
                properties.store(output, "Nytherix Mystery saved locations");
            }
        } catch (IOException exception) {
            LOGGER.error("Could not save Nytherix Mystery locations", exception);
        }
    }

    private static void loadLocations(MinecraftServer server) {
        Path file = locationsFile(server);
        if (!Files.exists(file)) return;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
            lobbyWorld = readWorld(server, properties.getProperty("lobby.dimension"));
            lobbyPos = readPos(properties.getProperty("lobby.pos"));
            arenaWorld = readWorld(server, properties.getProperty("arena.dimension"));
            arenaPos = readPos(properties.getProperty("arena.pos"));
            if (lobbyWorld == null) lobbyPos = null;
            if (arenaWorld == null) arenaPos = null;
            LOGGER.info("Loaded Nytherix Mystery lobby and arena locations.");
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("Could not load Nytherix Mystery locations", exception);
        }
    }

    private static ServerWorld readWorld(MinecraftServer server, String dimension) {
        if (dimension == null) return null;
        Identifier id = Identifier.tryParse(dimension);
        if (id == null) return null;
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id));
    }

    private static BlockPos readPos(String value) {
        if (value == null) return null;
        String[] parts = value.split(",");
        if (parts.length != 3) return null;
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private static ServerWorld findPlayerWorld(ServerPlayerEntity player, MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            if (world.getPlayers().contains(player)) return world;
        }
        return server.getOverworld();
    }

    private static void teleport(ServerPlayerEntity player, ServerWorld world, BlockPos pos) {
        player.teleport(world, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
            Set.of(), player.getYaw(), player.getPitch(), false);
    }

    private static List<ServerPlayerEntity> getQueuedPlayers(MinecraftServer server) {
        waitingPlayers.removeIf(uuid -> server.getPlayerManager().getPlayer(uuid) == null);
        List<ServerPlayerEntity> players = new ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (waitingPlayers.contains(player.getUuid())) players.add(player);
        }
        return players;
    }

    private static void tick(MinecraftServer server) {
        currentServer = server;
        if (!roundActive) {
            List<ServerPlayerEntity> queued = getQueuedPlayers(server);
            if (queued.size() >= MIN_PLAYERS) {
                if (countdown < 0) {
                    countdown = COUNTDOWN_SECONDS;
                    tickCounter = 0;
                    server.getPlayerManager().broadcast(Text.literal(
                        "Nytherix Mystery | Enough players! Round starts in " + COUNTDOWN_SECONDS + " seconds."), false);
                }
                tickCounter++;
                if (tickCounter >= 20) {
                    tickCounter = 0;
                    countdown--;
                    if (countdown > 0 && (countdown <= 5 || countdown == 10)) {
                        server.getPlayerManager().broadcast(Text.literal(
                            "Nytherix Mystery | Starting in " + countdown + "..."), false);
                    }
                    if (countdown <= 0) startRound(server);
                }
            } else if (countdown >= 0) {
                countdown = -1;
                tickCounter = 0;
                server.getPlayerManager().broadcast(Text.literal(
                    "Nytherix Mystery | Countdown cancelled. Waiting for more players."), false);
            }
            return;
        }

        // The killer tags other players by getting close; no damage action is used.
        List<ServerPlayerEntity> activePlayers = new ArrayList<>(server.getPlayerManager().getPlayerList());
        for (ServerPlayerEntity killer : activePlayers) {
            if (playerRoles.get(killer.getUuid()) != Role.KILLER || taggedPlayers.contains(killer.getUuid())) continue;
            for (ServerPlayerEntity target : activePlayers) {
                if (target == killer || taggedPlayers.contains(target.getUuid())) continue;
                if (!playerRoles.containsKey(target.getUuid()) || findPlayerWorld(killer, server) != findPlayerWorld(target, server)) continue;
                if (killer.squaredDistanceTo(target) <= 2.25) {
                    tagPlayer(target, server, "tagged by the killer");
                    checkRoundWinner(server);
                    if (!roundActive) return;
                }
            }
        }

        // Each NPC chooses the nearest eligible player in its own world.
        for (ServerWorld world : server.getWorlds()) {
            for (VillagerEntity bot : world.getEntitiesByType(EntityType.VILLAGER,
                entity -> isOurBot(entity))) {
                ServerPlayerEntity nearest = null;
                double nearestDistance = Double.MAX_VALUE;
                for (ServerPlayerEntity player : world.getPlayers()) {
                    if (taggedPlayers.contains(player.getUuid())) continue;
                    if (playerRoles.get(player.getUuid()) == Role.KILLER) continue;
                    if (!playerRoles.containsKey(player.getUuid())) continue;
                    double distance = bot.squaredDistanceTo(player);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = player;
                    }
                }
                if (nearest == null) continue;
                if (nearestDistance <= 2.25) {
                    tagPlayer(nearest, server, "tagged by a roaming NPC");
                    checkRoundWinner(server);
                    if (!roundActive) return;
                } else {
                    bot.getNavigation().startMovingTo(nearest, 0.9);
                }
            }
        }

        tickCounter++;
        if (tickCounter < 20) return;
        tickCounter = 0;
        secondsLeft--;
        if (secondsLeft == 120 || secondsLeft == 60 || secondsLeft == 30 || secondsLeft == 10) {
            server.getPlayerManager().broadcast(Text.literal(
                "Nytherix Mystery | " + secondsLeft + " seconds remaining!"), false);
        }
        checkRoundWinner(server);
        if (roundActive && secondsLeft <= 0) {
            finishRound(server, "Time is up! The innocent team wins!");
        }
    }

    private static void tagPlayer(ServerPlayerEntity player, MinecraftServer server, String reason) {
        if (!taggedPlayers.add(player.getUuid())) return;
        previousGameModes.putIfAbsent(player.getUuid(), player.getGameMode());
        player.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
        player.sendMessage(Text.literal("You were tagged! Wait for the next round."), false);
        server.getPlayerManager().broadcast(Text.literal(
            player.getName().getString() + " was " + reason + "!"), false);
    }

    private static void checkRoundWinner(MinecraftServer server) {
        if (!roundActive) return;
        boolean killerAlive = false;
        boolean runnersAlive = false;
        for (Map.Entry<UUID, Role> entry : playerRoles.entrySet()) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || !player.isAlive() || taggedPlayers.contains(entry.getKey())) continue;
            if (entry.getValue() == Role.KILLER) killerAlive = true;
            else runnersAlive = true;
        }
        if (!killerAlive) {
            finishRound(server, "The killer is out! The innocent team wins!");
        } else if (!runnersAlive) {
            finishRound(server, "No innocents remain! The killer wins!");
        }
    }

    private static void startRound(MinecraftServer server) {
        if (roundActive) return;
        List<ServerPlayerEntity> players = getQueuedPlayers(server);
        if (players.size() < MIN_PLAYERS) {
            countdown = -1;
            server.getPlayerManager().broadcast(Text.literal(
                "Nytherix Mystery | Need at least " + MIN_PLAYERS + " players to start."), false);
            return;
        }

        ServerWorld world = arenaWorld != null ? arenaWorld :
            (lobbyWorld != null ? lobbyWorld : findPlayerWorld(players.get(0), server));
        BlockPos origin = arenaPos != null ? arenaPos :
            (lobbyPos != null ? lobbyPos : players.get(0).getBlockPos());

        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity player = players.get(i);
            teleport(player, world, origin.add((i % 4) * 2, 0, (i / 4) * 2));
        }

        removeOldBots(server);
        spawnBots(world, origin);
        taggedPlayers.clear();
        assignPlayerRoles(players, server);
        waitingPlayers.clear();
        roundActive = true;
        countdown = -1;
        secondsLeft = ROUND_SECONDS;
        tickCounter = 0;
        server.getPlayerManager().broadcast(Text.literal(
            "Nytherix Mystery | Round started! Survive for 3 minutes."), false);
    }

    private static void assignPlayerRoles(List<ServerPlayerEntity> players, MinecraftServer server) {
        playerRoles.clear();
        Collections.shuffle(players);
        if (players.size() >= 2) {
            playerRoles.put(players.get(0).getUuid(), Role.KILLER);
            playerRoles.put(players.get(1).getUuid(), Role.DETECTIVE);
            for (int i = 2; i < players.size(); i++) {
                playerRoles.put(players.get(i).getUuid(), Role.INNOCENT);
            }
        }
        for (ServerPlayerEntity player : players) {
            Role role = playerRoles.get(player.getUuid());
            player.sendMessage(Text.literal("Nytherix Mystery | Your role: " + role.name()), false);
            // Roles are identified by chat; rounds use proximity tags instead of weapons.
        }
        server.getPlayerManager().broadcast(Text.literal(
            "Nytherix Mystery | Roles assigned. The round is live!"), false);
    }

    private static void spawnBots(ServerWorld world, BlockPos origin) {
        for (int i = 0; i < BOT_NAMES.length; i++) {
            int dx = (i % 3) * 2 - 2;
            int dz = (i / 3) * 3 + 2;
            VillagerEntity bot = EntityType.VILLAGER.spawn(
                world, origin.add(dx, 0, dz), SpawnReason.COMMAND);
            if (bot != null) {
                bot.setCustomName(Text.literal(BOT_NAMES[i]));
                bot.setCustomNameVisible(true);
                bot.setPersistent();
            }
        }
    }

    private static boolean isOurBot(VillagerEntity villager) {
        return villager.getCustomName() != null &&
            Arrays.asList(BOT_NAMES).contains(villager.getCustomName().getString());
    }

    private static void removeOldBots(MinecraftServer server) {
        for (ServerWorld world : server.getWorlds()) {
            for (VillagerEntity bot : world.getEntitiesByType(
                EntityType.VILLAGER, entity -> isOurBot(entity))) {
                bot.discard();
            }
        }
    }

    private static void finishRound(MinecraftServer server, String message) {
        roundActive = false;
        secondsLeft = 0;
        countdown = -1;
        tickCounter = 0;
        taggedPlayers.clear();
        playerRoles.clear();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            net.minecraft.world.GameMode oldMode = previousGameModes.remove(player.getUuid());
            if (oldMode != null && player.getGameMode() != oldMode) player.changeGameMode(oldMode);
        }
        previousGameModes.clear();
        removeOldBots(server);
        if (lobbyPos != null && lobbyWorld != null) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                teleport(player, lobbyWorld, lobbyPos);
            }
        }
        server.getPlayerManager().broadcast(Text.literal("Nytherix Mystery | " + message), false);
    }
}
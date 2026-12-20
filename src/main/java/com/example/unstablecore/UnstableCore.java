package com.example.unstablecore;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class UnstableCore implements ModInitializer {

    public static final String MOD_ID = "unstablecore";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static volatile boolean enforceHardcore = true;

    private UnstableConfig config;
    private Component kickMessage;
    private Holder<SoundEvent> deathSound;
    private SoundSource deathSoundSource;
    private final List<PendingKick> pendingKicks = new ArrayList<>();

    public static boolean isEnforceHardcore() {
        return enforceHardcore;
    }

    @Override
    public void onInitialize() {
        config = UnstableConfig.load(LOGGER);
        enforceHardcore = config.enforceHardcore;

        kickMessage = Component.literal(config.kickTitle)
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                .append(Component.literal("\n"))
                .append(Component.literal(config.kickSubtitle).withStyle(ChatFormatting.GRAY));

        deathSound = resolveSound(config.deathSoundId);
        deathSoundSource = resolveSoundSource(config.deathSoundSource);

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (config.enforceHardcore) {
                server.setDifficulty(Difficulty.HARD, true);
                server.setDifficultyLocked(true);
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer dead) {
                onPlayerDeath(dead);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(this::processPendingKicks);
    }

    private void onPlayerDeath(ServerPlayer dead) {
        MinecraftServer server = dead.level().getServer();

        if (config.playDeathSound) {
            long seed = ThreadLocalRandom.current().nextLong();
            for (ServerPlayer target : server.getPlayerList().getPlayers()) {
                target.connection.send(new ClientboundSoundEntityPacket(
                        deathSound,
                        deathSoundSource,
                        target,
                        config.deathSoundVolume,
                        config.deathSoundPitch,
                        seed
                ));
            }
        }

        if (!config.banOps && server.getPlayerList().isOp(dead.nameAndId())) {
            return;
        }

        UserBanListEntry entry = new UserBanListEntry(
                dead.nameAndId(),
                new Date(),
                config.banSource,
                null,
                config.banReason
        );
        server.getPlayerList().getBans().add(entry);

        pendingKicks.add(new PendingKick(dead.getUUID(), config.kickDelayTicks));
    }

    private void processPendingKicks(MinecraftServer server) {
        if (pendingKicks.isEmpty()) {
            return;
        }

        Iterator<PendingKick> it = pendingKicks.iterator();
        while (it.hasNext()) {
            PendingKick pending = it.next();
            if (--pending.ticksRemaining <= 0) {
                it.remove();
                ServerPlayer player = server.getPlayerList().getPlayer(pending.uuid);
                if (player != null && player.connection != null) {
                    player.connection.disconnect(kickMessage);
                }
            }
        }
    }

    private Holder<SoundEvent> resolveSound(String rawId) {
        try {
            Identifier id = Identifier.parse(rawId);
            return BuiltInRegistries.SOUND_EVENT.get(id)
                    .map(ref -> (Holder<SoundEvent>) ref)
                    .orElseGet(() -> {
                        LOGGER.warn("Unknown sound '{}', falling back to entity.wither.spawn.", rawId);
                        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WITHER_SPAWN);
                    });
        } catch (Exception e) {
            LOGGER.warn("Invalid sound identifier '{}', falling back to entity.wither.spawn.", rawId);
            return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WITHER_SPAWN);
        }
    }

    private SoundSource resolveSoundSource(String rawSource) {
        try {
            return SoundSource.valueOf(rawSource.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            LOGGER.warn("Invalid deathSoundSource '{}', defaulting to MASTER.", rawSource);
            return SoundSource.MASTER;
        }
    }

    private static final class PendingKick {
        final UUID uuid;
        int ticksRemaining;

        PendingKick(UUID uuid, int ticksRemaining) {
            this.uuid = uuid;
            this.ticksRemaining = ticksRemaining;
        }
    }
}

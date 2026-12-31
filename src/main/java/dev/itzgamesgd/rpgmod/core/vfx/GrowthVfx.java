package dev.itzgamesgd.rpgmod.core.vfx;

import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side coordinator for growth moment visual effects and dev commands.
 * Broadcasts {@link GrowthEffect} packets to all players within {@value #SEEN_RADIUS} blocks.
 */
public final class GrowthVfx {
    public static final double SEEN_RADIUS = 48.0;

    /** Provisional E~S grade colors (documented as temporary in docs/design/ASSETS.md). */
    public static final int[] GRADE_COLORS = {
            0xB8BFC8, // E: cool silver-gray
            0x5EE082, // D: emerald green
            0x4EA8FF, // C: sapphire blue
            0xC07BFF, // B: royal amethyst
            0xFFC847, // A: solar gold
            0xFF5C6C  // S: mythic crimson
    };

    private static final DustParticleOptions BREAKTHROUGH_VIOLET = new DustParticleOptions(0xB05CFF, 1.35F);
    private static final List<Consumer<GrowthEffect>> LISTENERS = new CopyOnWriteArrayList<>();
    private static boolean installed;

    private GrowthVfx() {
    }

    public static void install() {
        if (installed) return;
        installed = true;
        PayloadTypeRegistry.clientboundPlay().register(GrowthEffect.TYPE, GrowthEffect.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SmithingUiStylePayload.TYPE, SmithingUiStylePayload.CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> GrowthVfxCommands.register(dispatcher));
    }

    /** Provisional RGB color for a 0-based grade index (0 = E .. 5 = S). */
    public static int gradeColor(int tier) {
        int idx = Math.clamp(tier, 0, GRADE_COLORS.length - 1);
        return GRADE_COLORS[idx];
    }

    /** Broadcasts a growth effect centered on the player to everyone nearby, including the player. */
    public static void send(ServerPlayer actor, GrowthEffect.Kind kind, int color, String variant) {
        ServerLevel level = actor.level();
        Vec3 at = actor.position();
        GrowthEffect effect = new GrowthEffect(kind, actor.getId(), at, color, variant == null ? "" : variant.toLowerCase(Locale.ROOT));
        for (ServerPlayer watcher : PlayerLookup.around(level, at, SEEN_RADIUS)) {
            if (ServerPlayNetworking.canSend(watcher, GrowthEffect.TYPE)) {
                ServerPlayNetworking.send(watcher, effect);
            }
        }
        // Refined breakthrough violet dust burst visible even without custom renderer state.
        if (kind == GrowthEffect.Kind.BREAKTHROUGH) {
            level.sendParticles(BREAKTHROUGH_VIOLET, at.x, at.y + 1.0, at.z, 26, 0.55, 0.65, 0.55, 0.04);
        }
        for (Consumer<GrowthEffect> listener : LISTENERS) {
            listener.accept(effect);
        }
    }

    /**
     * The sounds of a breakthrough, out of ones that are already there.
     *
     * @param own whether the player hears them too: their smithing window has its own, in time with its picture
     */
    public static void playBreakthroughSound(ServerPlayer player, boolean own) {
        ServerLevel level = player.level();
        ServerPlayer except = own ? null : player;
        level.playSound(except, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.55F, 0.72F);
        level.playSound(except, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.15F);
        level.playSound(except, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.75F, 1.0F);
        level.playSound(except, player.blockPosition(), RpgSounds.STONE.event(), SoundSource.PLAYERS, 0.55F, 1.25F);
    }

    /** Plays a dev-preview sound matching the requested growth effect using existing sounds only. */
    static void playPreviewSound(ServerPlayer player, GrowthEffect.Kind kind, String variant) {
        ServerLevel level = player.level();
        switch (kind) {
            case ENHANCE -> level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6F, 1.2F);
            case BREAKTHROUGH -> playBreakthroughSound(player, true);
            case RUNE_EQUIP -> {
                level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.1F);
                if ("fire".equals(variant)) RpgSounds.FLAMES.play(player, 0.55, 1.15);
                else if ("lightning".equals(variant)) RpgSounds.SPARK.play(player, 0.55, 1.15);
                else if ("wind".equals(variant)) RpgSounds.GUST.play(player, 0.6, 1.05);
                else if ("ice".equals(variant)) RpgSounds.FREEZE.play(player, 0.5, 1.15);
            }
            case RUNE_UNEQUIP -> level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.6F, 0.85F);
            case RUNE_COMBINE -> level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.15F);
            case LEVEL_UP -> RpgSounds.LEVEL_UP.play(player, 0.8, 1.0);
        }
    }

    /** Test hook: registers a listener invoked whenever {@link #send} dispatches an effect. */
    public static AutoCloseable listen(Consumer<GrowthEffect> listener) {
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    /** Helper for sending a rune infusion / combine / unequip effect using element defaults. */
    public static void sendRune(ServerPlayer player, GrowthEffect.Kind kind, String element) {
        send(player, kind, GrowthParticles.elementColor(element), element);
    }
}

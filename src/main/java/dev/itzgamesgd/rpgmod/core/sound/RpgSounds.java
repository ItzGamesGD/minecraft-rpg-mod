package dev.itzgamesgd.rpgmod.core.sound;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The mod's own sounds (decision 0083), made by {@code tools/sounds}. Which files each of them plays stands in
 * {@code assets/rpgmod/sounds.json}, so one more file is one more name there and nothing here. Data files name them too,
 * such as {@code rpgmod:skill.dash}. How loud each is lies in its file, so that all of them are played at about 1. Music
 * is not among them: it is a {@link Soundtrack}.
 */
public enum RpgSounds {
    SWING("combat.swing", true),
    /** The third blow of a sword, and whatever a boss swings. */
    SWING_HEAVY("combat.swing_heavy", true),
    HIT("combat.hit", true),
    HIT_HEAVY("combat.hit_heavy", true),
    /** The last blow of the sword (decision 0073). */
    FINISHER("combat.finisher", false),
    GUARD("combat.guard", true),
    PARRY("combat.parry", true),
    DODGE("combat.dodge", true),
    /** A blow has gone past whoever dodged it. */
    DODGED("combat.dodged", false),
    /** A blow does not get through. */
    BLOCKED("combat.blocked", true),
    /** Somebody has lost their footing and stands open. */
    BROKEN("combat.broken", false),
    /** The next blow can be parried. */
    WARNING_YELLOW("combat.warning_yellow", false),
    /** The next blow can only be dodged. */
    WARNING_RED("combat.warning_red", false),
    SMASH("combat.smash", true),
    /** A boss begins to fight, or changes. */
    RISE("combat.rise", false),
    HEAVY_STEP("combat.heavy_step", true),
    VANISH("combat.vanish", true),
    AXE_THROWN("combat.axe_thrown", true),
    AXE_CAUGHT("combat.axe_caught", true),
    DASH("skill.dash", true),
    WAVE("skill.wave", true),
    /** Strength is drawn together just before a great blow. */
    GATHER("skill.gather", false),
    FLAMES("skill.flames", true),
    BLAST("skill.blast", true),
    /** Something catches fire and goes on glowing. */
    KINDLE("skill.kindle", true),
    SPARK("skill.spark", true),
    THUNDER("skill.thunder", true),
    /** Wind that cuts, and wind that goes round and round. */
    GUST("skill.gust", true),
    WHIRLWIND("skill.whirlwind", true),
    /** Something freezes over, and ice breaks. */
    FREEZE("skill.freeze", true),
    SHATTER("skill.shatter", true),
    /** The violet stone, when it grows or breaks. */
    STONE("world.stone", true),
    /** Comes with a notice, as the next one does: something is done that one worked for. */
    DONE("quest.done", false),
    LEVEL_UP("quest.level_up", false),
    /** A button of the mod's windows. */
    CLICK("ui.click", false);

    /** What is heard again and again is never quite as high as the last time. */
    private static final float VARIES = 0.05F;

    private final String path;
    private final boolean varies;
    private Holder<SoundEvent> event;

    RpgSounds(String path, boolean varies) {
        this.path = path;
        this.varies = varies;
    }

    /** Called once by the mod. */
    public static void install() {
        for (RpgSounds sound : values()) {
            Identifier id = RpgIds.id(sound.path);
            sound.event = Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
        }
    }

    /** Its name in {@code sounds.json}, and in data files after {@code rpgmod:}. */
    public String path() {
        return path;
    }

    public SoundEvent event() {
        return event.value();
    }

    /** From somebody, for everyone near. A volume above 1 is not louder but heard from farther away. */
    public void play(Entity from, double volume, double pitch) {
        if (from.level() instanceof ServerLevel level) play(level, from.position(), from.getSoundSource(), volume, pitch);
    }

    public void play(ServerLevel level, Vec3 at, SoundSource source, double volume, double pitch) {
        float off = varies ? 1 + VARIES * (2 * level.getRandom().nextFloat() - 1) : 1;
        level.playSound(null, at.x, at.y, at.z, event, source, (float) volume, (float) pitch * off);
    }
}

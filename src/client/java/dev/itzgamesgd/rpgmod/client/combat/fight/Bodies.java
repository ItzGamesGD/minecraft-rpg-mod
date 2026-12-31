package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/** What is seen on somebody for a while, such as flames or frost ({@link Lasting}), and until when. */
public final class Bodies {
    /** @param since when it began, however often it was said again; {@code until} is when it is over, and {@code much} how much of it there is */
    record On(float since, float until, float much) {
    }

    private static final Map<Integer, Map<String, On>> ON = new HashMap<>();

    private Bodies() {
    }

    static void clear() {
        ON.clear();
    }

    static void on(ClientLevel level, Lasting lasting) {
        Map<String, On> looks = ON.computeIfAbsent(lasting.entity(), id -> new HashMap<>());
        float now = FightEffects.now();
        On before = looks.get(lasting.look());
        if (lasting.ticks() > 0) looks.put(lasting.look(), new On(before == null ? now : before.since, now + lasting.ticks(), lasting.much()));
        else if (looks.remove(lasting.look()) != null) over(level, lasting.entity(), lasting.look());
    }

    static void tick(ClientLevel level) {
        float now = FightEffects.now();
        // Whoever is not there any more takes it along, but ice breaks.
        for (int id : Map.copyOf(ON).keySet()) {
            Entity who = level.getEntity(id);
            boolean gone = who == null || !who.isAlive();
            ON.get(id).entrySet().removeIf(one -> {
                if (!gone && now <= one.getValue().until) return false;
                over(level, id, one.getKey());
                return true;
            });
            if (ON.get(id).isEmpty()) ON.remove(id);
        }
    }

    private static void over(ClientLevel level, int id, String look) {
        Entity who = level.getEntity(id);
        if (who != null && look.equals(Lasting.ICE)) Ices.breaks(who);
    }

    /** Whether somebody's weapon waits for its next blow. */
    public static boolean charged(int entity) {
        On one = ON.getOrDefault(entity, Map.of()).get(Lasting.BLADE);
        return one != null && FightEffects.now() < one.until;
    }

    /** Everyone with this look who is there now. */
    static Map<Entity, On> with(ClientLevel level, String look) {
        Map<Entity, On> all = new HashMap<>();
        ON.forEach((id, looks) -> {
            Entity who = looks.containsKey(look) ? level.getEntity(id) : null;
            if (who != null) all.put(who, looks.get(look));
        });
        return all;
    }

    /** Whether it is the player themselves, who looks out of their own eyes. */
    static boolean own(Entity who) {
        Minecraft client = Minecraft.getInstance();
        return who == client.player && client.options.getCameraType().isFirstPerson();
    }
}

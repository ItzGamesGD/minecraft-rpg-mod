package dev.itzgamesgd.rpgmod.core;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Mobs that come for one player because the story says so (decision 0057). Published by combat. */
public interface RaidLookup {
    /** Those that came for this player and still stand. */
    List<Mob> standing(ServerPlayer player);

    /**
     * Sends these after the player. They are gone once the player has left them far behind.
     *
     * @param from where they come from, ground one can stand on
     */
    void send(ServerPlayer player, List<Identifier> mobs, Vec3 from);

    /**
     * Sends these to make trouble somewhere until the player comes, also where goblins do not go otherwise.
     *
     * @param to where they go, ground one can stand on
     */
    void storm(ServerPlayer player, List<Identifier> mobs, Vec3 from, Vec3 to);

    /** The same without a horn, for those who come more than once: one is blown for all of them. Returns who came. */
    List<Mob> join(ServerPlayer player, List<Identifier> mobs, Vec3 from, Vec3 to);

    /** Takes away all that came for this player. */
    void callOff(ServerPlayer player);
}

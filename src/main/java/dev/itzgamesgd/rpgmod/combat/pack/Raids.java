package dev.itzgamesgd.rpgmod.combat.pack;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.ui.Titles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Mobs that come after one player because a scene brings them (decision 0057). Unlike a pack they have no spot of their
 * own: they stay around where the player was when they were sent, or fought them last if it is a boss, and are taken away
 * once that player is far off or gone.
 */
final class Raids implements RaidLookup {
    /** On every one of them, so that one that was saved with its chunk is recognized. */
    private static final String TAG = "rpgmod.raid";
    private static final int EVERY_TICKS = 20;
    private static final int STROLL = 6;

    private final Map<UUID, List<Mob>> sent = new HashMap<>();
    private final List<Entity> strays = new ArrayList<>();

    static Raids install() {
        Raids raids = new Raids();
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.entityTags().contains(TAG) && raids.sent.values().stream().noneMatch(mobs -> mobs.contains(entity))) raids.strays.add(entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(raids::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            raids.sent.clear();
            raids.strays.clear();
        });
        return raids;
    }

    private void tick(MinecraftServer server) {
        strays.forEach(Entity::discard);
        strays.clear();
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        sent.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            entry.getValue().removeIf(mob -> {
                boolean left = player == null || player.level() != mob.level() || player.distanceTo(mob) > PackKeeper.LEAVES;
                if (left && mob instanceof Boss boss) boss.leave();
                else if (left) mob.discard();
                // Someone who ran from it is followed: a boss fights around its home.
                else if (mob instanceof Boss boss && !boss.fighting() && !Goblins.isSafe(player.level(), player.getX(), player.getZ())) boss.setHomeTo(player.blockPosition(), STROLL);
                return left || !mob.isAlive();
            });
            return entry.getValue().isEmpty();
        });
    }

    @Override
    public List<Mob> standing(ServerPlayer player) {
        return sent.getOrDefault(player.getUUID(), List.of()).stream().filter(Entity::isAlive).toList();
    }

    @Override
    public void send(ServerPlayer player, List<Identifier> mobs, Vec3 from) {
        ServerLevel level = player.level();
        // Goblins would only turn around there.
        if (level.getDifficulty() == Difficulty.PEACEFUL || Goblins.isSafe(level, player.getX(), player.getZ())) return;
        BlockPos home = player.blockPosition();
        for (int i = 0; i < mobs.size(); i++) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(mobs.get(i)).orElse(null);
            if (type == null || !(type.create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) continue;
            // Beside each other where there is room.
            double turn = 2 * Math.PI * i / mobs.size();
            Vec3 beside = from.add(1.2 * Math.cos(turn), 0, 1.2 * Math.sin(turn));
            Vec3 at = mobs.size() > 1 && level.noCollision(type.getSpawnAABB(beside)) ? beside : from;
            float facing = (float) Math.toDegrees(Math.atan2(player.getZ() - at.z, player.getX() - at.x)) - 90;
            mob.snapTo(at.x, at.y, at.z, facing, 0);
            mob.setYHeadRot(facing);
            mob.setPersistenceRequired();
            if (mob instanceof Goblin goblin) goblin.belongTo(home, STROLL);
            else mob.setHomeTo(home, STROLL);
            mob.addTag(TAG);
            sent.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(mob);
            level.addFreshEntity(mob);
            mob.setTarget(player);
            if (mob instanceof Boss) Titles.show(player, mob.getDisplayName().copy().withStyle(ChatFormatting.RED), Optional.empty(), 40);
        }
    }
}

package dev.itzgamesgd.rpgmod.combat.pack;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Mobs that come after one player because a scene brings them (decision 0057). Unlike a pack they have no spot of their
 * own: they stay around where the player was when they were sent, or fought them last if it is a boss, or around the spot
 * they storm, and are taken away once that player is far off or gone.
 */
final class Raids implements RaidLookup {
    /** On every one of them, so that one that was saved with its chunk is recognized. */
    private static final String TAG = "rpgmod.raid";
    /** On a boss that was sent after somebody, until it has come up to them. */
    private static final String COMES = "rpgmod.raid.comes";
    private static final int EVERY_TICKS = 20;
    private static final int STROLL = 6;
    private static final double HORN = 12;
    /** From how near a boss begins. */
    private static final double MEETS = 12;
    /** Those who storm a place may be at its other end. */
    private static final int STORMS = 160;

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
                boolean left = player == null || player.level() != mob.level() || player.distanceTo(mob) > (mob instanceof Goblin goblin && goblin.storms() ? STORMS : PackKeeper.LEAVES);
                if (left && mob instanceof Boss boss) boss.leave();
                else if (left) mob.discard();
                else if (mob instanceof Boss boss) follow(boss, player);
                return left || !mob.isAlive();
            });
            return entry.getValue().isEmpty();
        });
    }

    /** A boss fights around its home. That goes along with whoever walks on before it has come up to them, and with whoever has run from it. */
    private static void follow(Boss boss, ServerPlayer player) {
        if (boss.distanceTo(player) < MEETS) boss.removeTag(COMES);
        boolean follows = !boss.fighting() || boss.entityTags().contains(COMES);
        if (follows && !Goblins.isSafe(player.level(), player.getX(), player.getZ())) boss.setHomeTo(player.blockPosition(), STROLL);
    }

    @Override
    public List<Mob> standing(ServerPlayer player) {
        return sent.getOrDefault(player.getUUID(), List.of()).stream().filter(Entity::isAlive).toList();
    }

    @Override
    public void send(ServerPlayer player, List<Identifier> mobs, Vec3 from) {
        // Goblins would only turn around there.
        if (Goblins.isSafe(player.level(), player.getX(), player.getZ())) return;
        for (Mob mob : come(player, mobs, from, player.position(), false)) {
            mob.setTarget(player);
            if (!(mob instanceof Boss)) continue;
            mob.addTag(COMES);
            Notices.large(player, Notice.Look.DANGER, 80, mob.getDisplayName());
        }
        if (standing(player).isEmpty()) return;
        // Heard from that side, however far off it is.
        Vec3 horn = player.getEyePosition().add(from.subtract(player.position()).normalize().scale(HORN));
        player.connection.send(new ClientboundSoundPacket(SoundEvents.RAID_HORN, SoundSource.HOSTILE, horn.x, horn.y, horn.z, 2, 1, player.getRandom().nextLong()));
    }

    @Override
    public List<Mob> join(ServerPlayer player, List<Identifier> mobs, Vec3 from, Vec3 to) {
        return come(player, mobs, from, to, true);
    }

    @Override
    public void callOff(ServerPlayer player) {
        Optional.ofNullable(sent.remove(player.getUUID())).ifPresent(mobs -> mobs.forEach(Entity::discard));
    }

    /** Puts them into the world on their way there, to stay around it. */
    private List<Mob> come(ServerPlayer player, List<Identifier> mobs, Vec3 from, Vec3 to, boolean storms) {
        ServerLevel level = player.level();
        List<Mob> come = new ArrayList<>();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return come;
        BlockPos home = BlockPos.containing(to);
        for (int i = 0; i < mobs.size(); i++) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(mobs.get(i)).orElse(null);
            if (type == null || !(type.create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) continue;
            // Beside each other where there is room.
            double turn = 2 * Math.PI * i / mobs.size();
            Vec3 beside = from.add(1.2 * Math.cos(turn), 0, 1.2 * Math.sin(turn));
            Vec3 at = mobs.size() > 1 && level.noCollision(type.getSpawnAABB(beside)) ? beside : from;
            float facing = (float) Math.toDegrees(Math.atan2(to.z - at.z, to.x - at.x)) - 90;
            mob.snapTo(at.x, at.y, at.z, facing, 0);
            mob.setYHeadRot(facing);
            mob.setPersistenceRequired();
            if (mob instanceof Goblin goblin) goblin.belongTo(home, STROLL, storms);
            else mob.setHomeTo(home, STROLL);
            mob.addTag(TAG);
            sent.computeIfAbsent(player.getUUID(), id -> new ArrayList<>()).add(mob);
            level.addFreshEntity(mob);
            come.add(mob);
        }
        return come;
    }
}

package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.ui.Titles;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Brings the bandit chief out at his own place (decision 0040): when someone who has a reason to be there walks into it,
 * he comes out of the far side and his men close the way behind. Once nobody is near, the place is quiet again. Only when
 * he last fell is remembered.
 */
public final class BossSites {
    /** On a boss that came out by itself, and on its men, so that one saved with its chunk is recognized. */
    static final String TAG = "rpgmod.boss_site";
    private static final int EVERY_TICKS = 10;
    /** This close to the middle counts as having walked in. */
    private static final int WALKED_IN = 12;
    /** Nobody this near for this long, and the place is quiet again. */
    private static final int NEAR = 48;
    private static final int QUIET_TICKS = 200;
    /** How soon it comes out again for someone who has not beaten it, so that it does not rise over its own body. */
    private static final int AGAIN_TICKS = 400;
    private static final int ENTRANCE_TICKS = 50;
    private static final int SHORT_ENTRANCE_TICKS = 20;

    private final PlaceLookup places;
    /** Asked for each time: people start after combat does. */
    private final Supplier<Optional<VoiceLookup>> voices;
    /** Who has seen it come out since the server started: for them it does not take as long. */
    private final Set<UUID> seen = new HashSet<>();
    private final List<Entity> strays = new ArrayList<>();
    private Boss boss;
    private int quiet;

    private static BossSites installed;

    private BossSites(PlaceLookup places, Supplier<Optional<VoiceLookup>> voices) {
        this.places = places;
        this.voices = voices;
    }

    /** Called once by the combat module. */
    public static void install(PlaceLookup places, Supplier<Optional<VoiceLookup>> voices) {
        BossSites sites = new BossSites(places, voices);
        installed = sites;
        ServerTickEvents.END_SERVER_TICK.register(sites::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> sites.loaded(entity));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> sites.clear());
    }

    /** The boss that is out now, if any. For tests. */
    public static Boss out() {
        return installed.boss != null && installed.boss.isAlive() ? installed.boss : null;
    }

    private void clear() {
        boss = null;
        quiet = 0;
        seen.clear();
        strays.clear();
    }

    /** What was saved with a chunk is not one of ours any more. */
    private void loaded(Entity entity) {
        if (!entity.entityTags().contains(TAG) || entity == boss || boss != null && boss.leads(entity)) return;
        strays.add(entity);
    }

    private void tick(MinecraftServer server) {
        // Not while they join: the game does not expect that.
        strays.forEach(Entity::discard);
        strays.clear();
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        EntityType<Boss> type = Bosses.type(Bosses.Kind.BANDIT_CHIEF);
        BossPlan plan = Bosses.plan(type);
        BossPlan.Site site = plan.site().orElse(null);
        if (site == null) return;
        PlaceLookup.Anchor at = places.anchor(server, site.place()).orElse(null);
        if (at == null) return;
        ServerLevel level = server.overworld();
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
        BlockPos middle = at.column(0, 0);
        if (boss != null && !boss.isAlive()) {
            if (boss.isDeadOrDying()) {
                BossSiteMemory.of(server).fell(id, level.getGameTime());
                Boss fallen = boss;
                say(fallen, level.players().stream().filter(p -> p.distanceTo(fallen) < NEAR).toList(), site.falls());
            }
            boss = null;
        }
        // Asking for the height of land that is not there would make it.
        if (!level.isPositionEntityTicking(middle)) return;
        middle = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle);
        List<ServerPlayer> players = level.players().stream().filter(p -> p.isAlive() && p.gameMode.isSurvival()).toList();
        if (boss != null) {
            BlockPos here = middle;
            boolean near = players.stream().anyMatch(p -> Math.hypot(p.getX() - here.getX(), p.getZ() - here.getZ()) < NEAR);
            quiet = near || boss.fighting() ? 0 : quiet + EVERY_TICKS;
            if (quiet >= QUIET_TICKS) {
                boss.discard();
                boss = null;
            }
            return;
        }
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        BlockPos here = middle;
        List<ServerPlayer> called = players.stream().filter(p -> Math.hypot(p.getX() - here.getX() - 0.5, p.getZ() - here.getZ() - 0.5) <= WALKED_IN
                && Math.abs(p.getY() - here.getY()) <= 8 && site.callWhen().test(p)).toList();
        if (called.isEmpty()) return;
        boolean first = called.stream().anyMatch(p -> !site.beatenWhen().test(p));
        long since = level.getGameTime() - BossSiteMemory.of(server).fellAt(id);
        if (since < (first ? AGAIN_TICKS : site.respawnSeconds() * 20L)) return;
        comeOut(level, type, plan, site, at, middle, called);
    }

    private void comeOut(ServerLevel level, EntityType<Boss> type, BossPlan plan, BossPlan.Site site, PlaceLookup.Anchor at, BlockPos middle,
                         List<ServerPlayer> called) {
        // Out of the trees across from the way in.
        BlockPos from = ground(level, at.column(-site.entranceX(), -site.entranceZ()), middle);
        Boss made = type.create(level, null, from, EntitySpawnReason.EVENT, false, false);
        if (made == null) return;
        made.addTag(TAG);
        made.setHomeTo(middle, plan.arena());
        float yaw = (float) Math.toDegrees(Math.atan2(-(middle.getX() - from.getX()), middle.getZ() - from.getZ()));
        made.snapTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, yaw, 0);
        made.setYHeadRot(yaw);
        made.setYBodyRot(yaw);
        boolean known = called.stream().allMatch(p -> seen.contains(p.getUUID()));
        made.makeEntrance(known ? SHORT_ENTRANCE_TICKS : ENTRANCE_TICKS);
        // First, so that it is not taken for a stray as it joins the world.
        boss = made;
        quiet = 0;
        level.addFreshEntity(made);
        if (!known) {
            Component name = made.getDisplayName().copy().withStyle(ChatFormatting.RED);
            for (ServerPlayer player : called) Titles.show(player, name, Optional.empty(), 60);
            say(made, called, site.comes());
        }
        called.forEach(p -> seen.add(p.getUUID()));
        // Behind whoever came, on both sides of the way in.
        send(made, site, site.minions().atStart(), at.column(site.entranceX(), site.entranceZ()), at.column(site.entranceZ(), -site.entranceX()));
    }

    private void say(Boss speaker, List<ServerPlayer> listeners, Optional<String> text) {
        text.ifPresent(key -> voices.get().ifPresent(voice -> listeners.forEach(p -> voice.speak(p, speaker, Component.translatable(key)))));
    }

    /** More of them, from both sides, when the boss calls. */
    static void callMinions(Boss boss, BossPlan plan, BossPlan.Site site) {
        ServerLevel level = (ServerLevel) boss.level();
        PlaceLookup.Anchor at = installed.places.anchor(level.getServer(), site.place()).orElse(null);
        if (at == null) return;
        installed.send(boss, site, site.minions().secondPhase(), at.column(0, 0), at.column(site.entranceZ(), -site.entranceX()));
    }

    /**
     * @param spot   where they gather
     * @param across a column that shows which way is sideways from there
     */
    private void send(Boss leader, BossPlan.Site site, int count, BlockPos spot, BlockPos across) {
        ServerLevel level = (ServerLevel) leader.level();
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(site.minions().mob()).orElse(null);
        if (type == null) return;
        BlockPos middle = leader.getHomePosition();
        double sideX = across.getX() - middle.getX();
        double sideZ = across.getZ() - middle.getZ();
        double length = Math.max(1, Math.hypot(sideX, sideZ));
        for (int i = 0; i < count; i++) {
            // Left, right, further left, further right.
            double off = (i / 2 * 3 + 3) * (i % 2 == 0 ? 1 : -1);
            BlockPos column = BlockPos.containing(spot.getX() + 0.5 + sideX / length * off, spot.getY(), spot.getZ() + 0.5 + sideZ / length * off);
            BlockPos at = ground(level, column, middle);
            if (!(type.create(level, null, at, EntitySpawnReason.EVENT, false, false) instanceof Mob mob)) continue;
            mob.setPersistenceRequired();
            mob.setHomeTo(middle, leader.getHomeRadius());
            mob.addTag(TAG);
            leader.join(mob);
            level.addFreshEntity(mob);
        }
    }

    /** The ground of a column, or the height of the middle where it is far off: a tree stands there, or a hole. */
    private static BlockPos ground(ServerLevel level, BlockPos column, BlockPos middle) {
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        return Math.abs(at.getY() - middle.getY()) <= 3 ? at : column.atY(middle.getY());
    }
}

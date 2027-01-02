package dev.itzgamesgd.rpgmod.combat.pack;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the packs' mobs where they belong. They exist only while someone is around: they appear out of sight as a player
 * comes along and are taken away once everybody has left. Only who has fallen is remembered ({@link PackMemory}).
 */
public final class PackKeeper {
    /** They appear when someone is this near, but not while someone is as near as {@link #SEEN}. */
    public static final int COMES = 64;
    public static final int SEEN = 32;
    /** And go when nobody is this near any more. */
    public static final int LEAVES = 96;
    /** On every mob of a pack, so that one that was saved with its chunk is recognized. */
    public static final String TAG = "rpgmod.pack";
    /** How much higher or lower than that they may stand. */
    private static final int SLOPE = 5;

    /** So far below its ground one is lost after so many rounds, if nobody is this near to it. */
    private static final int DEEP = 7;
    private static final int LOST_ROUNDS = 5;
    private static final double AT_THEM = 12;

    private record Member(String pack, int number) {
    }

    /** So many rounds with someone close and nobody there, and they come in sight after all. */
    private static final int MISSED_ROUNDS = 3;

    private final Map<Member, Mob> standing = new HashMap<>();
    private final Map<String, Integer> missed = new HashMap<>();
    private final Map<Mob, Integer> below = new HashMap<>();
    private final List<Entity> strays = new ArrayList<>();

    /**
     * Looks after one pack. Call it about once a second.
     *
     * @param road    ground that is surely free, at the height one walks at: the middle of the road, or the pack's own spot in a place
     * @param home    the column they gather around
     * @param players where everyone is for whom the pack is there
     */
    public void tend(ServerLevel level, String id, Pack pack, BlockPos road, BlockPos home, List<Vec3> players) {
        standing.values().removeIf(Entity::isRemoved);
        double nearest = players.stream().mapToDouble(p -> Math.hypot(p.x - home.getX() - 0.5, p.z - home.getZ() - 0.5)).min().orElse(Double.MAX_VALUE);
        if (nearest > LEAVES) {
            dismiss(id);
            return;
        }
        if (nearest > COMES) return;
        if (!players.isEmpty()) fetch(level, id, pack, road, home);
        // Someone who joined or was put down right here never came along the road, and would find nobody (decision 0042).
        boolean seen = nearest <= SEEN;
        if (!seen || !standing(id).isEmpty()) missed.remove(id);
        else if (missed.merge(id, 1, Integer::sum) < MISSED_ROUNDS) return;
        if (seen && !standing(id).isEmpty()) return;
        PackMemory memory = PackMemory.of(level.getServer());
        if (!seen && memory.due(id, level.getGameTime())) memory.forget(id);
        for (int i = 0; i < pack.members().size(); i++) {
            Member member = new Member(id, i);
            if (!standing.containsKey(member) && !memory.hasFallen(id, i)) place(level, member, pack, road, home);
        }
    }

    /** Whoever has fallen down somewhere, or was pushed, and cannot come up again is put back, unless they are at somebody down there. */
    private void fetch(ServerLevel level, String id, Pack pack, BlockPos road, BlockPos home) {
        for (Mob mob : standing(id)) {
            boolean lost = mob.getY() < road.getY() - DEEP && (mob.getTarget() == null || mob.distanceTo(mob.getTarget()) > AT_THEM);
            if (!lost) below.remove(mob);
            else if (below.merge(mob, 1, Integer::sum) >= LOST_ROUNDS) {
                below.remove(mob);
                BlockPos at = spot(level, mob.getType(), road, home, pack.spread());
                mob.setTarget(null);
                mob.snapTo(Vec3.atBottomCenterOf(at));
                mob.resetFallDistance();
            }
        }
        below.keySet().removeIf(Entity::isRemoved);
    }

    private void place(ServerLevel level, Member member, Pack pack, BlockPos road, BlockPos home) {
        Identifier mobId = pack.members().get(member.number);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(mobId).orElse(null);
        if (type == null) return;
        BlockPos at = spot(level, type, road, home, pack.spread());
        if (!(type.create(level, null, at, EntitySpawnReason.EVENT, false, false) instanceof Mob mob)) return;
        // Stays however long someone lingers nearby, and does not count towards the game's limit on monsters.
        mob.setPersistenceRequired();
        if (mob instanceof Goblin goblin) goblin.belongTo(home.atY(road.getY()), pack.spread() + 2, pack.spot() instanceof Pack.InPlace in && in.place().equals("forest_clearing"));
        else mob.setHomeTo(home.atY(road.getY()), pack.spread() + 2);
        pack.toughness().apply(mob);
        mob.addTag(TAG);
        // First, so that it is not taken for a stray as it joins the world.
        standing.put(member, mob);
        level.addFreshEntity(mob);
    }

    /** Free ground near the pack's spot; the road itself, which nothing grows on, if there is none. */
    private static BlockPos spot(ServerLevel level, EntityType<?> type, BlockPos road, BlockPos home, int spread) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    home.offset(random.nextInt(2 * spread + 1) - spread, 0, random.nextInt(2 * spread + 1) - spread));
            if (Math.abs(at.getY() - road.getY()) <= SLOPE && SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level, at, type)
                    && level.noCollision(type.getSpawnAABB(Vec3.atBottomCenterOf(at)))) return at;
        }
        return road;
    }

    /** Call it when any mob dies. */
    public void fell(Mob mob, Map<Identifier, Pack> packs) {
        if (!mob.entityTags().contains(TAG)) return;
        standing.forEach((member, m) -> {
            Pack pack = packs.get(Identifier.parse(member.pack));
            if (m == mob && pack != null) fell(mob, pack, member);
        });
    }

    private static void fell(Mob mob, Pack pack, Member member) {
        PackMemory.of(mob.level().getServer()).fell(member.pack, member.number, mob.level().getGameTime() + pack.respawnSeconds() * 20L);
    }

    /** Call it when anything joins the world: what was saved with a chunk is not one of ours any more. */
    void loaded(Entity entity) {
        if (entity.entityTags().contains(TAG) && !standing.containsValue(entity)) strays.add(entity);
    }

    /** Takes the strays away. Not while they join: the game does not expect that. */
    void sweep() {
        strays.forEach(Entity::discard);
        strays.clear();
    }

    /** Takes away the mobs of packs whose file is gone since the last {@code /reload}. */
    void keepOnly(Set<Identifier> packs) {
        standing.keySet().stream().map(Member::pack).distinct().filter(id -> !packs.contains(Identifier.parse(id))).toList().forEach(this::dismiss);
    }

    private void dismiss(String pack) {
        standing.entrySet().removeIf(e -> {
            if (!e.getKey().pack.equals(pack)) return false;
            e.getValue().discard();
            return true;
        });
    }

    /** Those of a pack that are in the world now. */
    public List<Mob> standing(String pack) {
        return standing.entrySet().stream().filter(e -> e.getKey().pack.equals(pack) && e.getValue().isAlive()).map(Map.Entry::getValue).toList();
    }

    void clear() {
        standing.clear();
        missed.clear();
        strays.clear();
    }
}

package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.MoveCues;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.Ambushed;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Titles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Whoever lies in wait for a player whose quest says so (decision 0067). It is a fight like any other until time is up
 * or the player would fall. Then one last blow knocks the sword away, however well they fought: the crack in it is to
 * blame. The screen goes dark, and they wake where somebody has brought them. Nobody dies, and nothing is lost but what
 * the story takes.
 */
public final class Ambushes {
    /** On all that belongs to one, so that what was saved with a chunk is recognized. */
    private static final String TAG = "rpgmod.ambush";
    private static final int EVERY_TICKS = 10;
    /** This far off the road still counts as walking along it. */
    private static final double OFF_ROAD = 48;
    /** Whoever comes to the rescuer's gate some other way is met this far from it. */
    private static final double AROUND_THE_GATE = 220;
    /** Who walks with the player is in it as well, if their quest waits for the same. */
    private static final double TOGETHER = 24;
    private static final int ENTRANCE_TICKS = 50;
    /** How far ahead it stops, and how far beside that it comes from. */
    private static final double AHEAD = 8;
    private static final double BESIDE = 6;
    /** It keeps up with whoever runs, and no more. */
    private static final double FAR = 5;
    private static final AttributeModifier CHASE = new AttributeModifier(RpgIds.id("ambush_chase"), 0.45, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    /** From this near the last blow looks like one. If it does not get there in time, it is put there. */
    private static final double NEAR = 3.4;
    private static final int CLOSING_TICKS = 80;
    private static final int LINE_TICKS = 75;
    private static final int DARKENS = 20;
    private static final int DARK = 50;
    private static final int LIGHTENS = 30;

    private enum Phase { FIGHT, CLOSING, BLOW, WORDS, DARK, WAKES }

    private static final class Running {
        final String id;
        final Ambush plan;
        final List<ServerPlayer> players;
        final Boss boss;
        /** The men and the swords on the ground. */
        final List<Entity> around = new ArrayList<>();
        /** Which slot each of them had in hand. */
        final Map<UUID, Integer> held = new HashMap<>();
        Phase phase = Phase.FIGHT;
        int into;
        int said;
        int nextLine;

        Running(String id, Ambush plan, List<ServerPlayer> players, Boss boss) {
            this.id = id;
            this.plan = plan;
            this.players = new ArrayList<>(players);
            this.boss = boss;
        }

        void turn(Phase next) {
            phase = next;
            into = 0;
        }

        boolean owns(Entity entity) {
            return entity == boss || around.contains(entity);
        }
    }

    private static Ambushes installed;

    private final DataFolder<Ambush> files = DataFolders.register("ambushes", (id, json) -> Ambush.parse(json), (all, problem) -> all.forEach((id, ambush) -> {
        if (ambush.kind().isEmpty()) problem.accept(id + " has unknown boss " + ambush.boss());
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(ambush.men())) problem.accept(id + " has unknown mob " + ambush.men());
        if (!DataFolders.has("npcs", RpgIds.id(ambush.rescue().npc()))) problem.accept(id + " names unknown npc " + ambush.rescue().npc());
    }));
    private final TrailLookup trails;
    private final PlaceLookup places;
    private final Supplier<Optional<StoryLookup>> story;
    private final Supplier<Optional<NpcLookup>> npcs;
    private final Supplier<Optional<VoiceLookup>> voices;
    private final List<Running> running = new ArrayList<>();
    private final List<Entity> strays = new ArrayList<>();

    private Ambushes(TrailLookup trails, PlaceLookup places, Supplier<Optional<StoryLookup>> story, Supplier<Optional<NpcLookup>> npcs, Supplier<Optional<VoiceLookup>> voices) {
        this.trails = trails;
        this.places = places;
        this.story = story;
        this.npcs = npcs;
        this.voices = voices;
    }

    /** Called once by the combat module. */
    public static void install(TrailLookup trails, PlaceLookup places, Supplier<Optional<StoryLookup>> story, Supplier<Optional<NpcLookup>> npcs, Supplier<Optional<VoiceLookup>> voices) {
        Ambushes ambushes = new Ambushes(trails, places, story, npcs, voices);
        installed = ambushes;
        ServerTickEvents.END_SERVER_TICK.register(ambushes::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.entityTags().contains(TAG) && ambushes.running.stream().noneMatch(run -> run.owns(entity))) ambushes.strays.add(entity);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || ambushes.running.stream().noneMatch(run -> run.around.contains(entity)) && ambushes.of(entity).filter(run -> run.phase != Phase.FIGHT).isEmpty());
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || ambushes.of(entity).map(run -> ambushes.wouldFall(run, entity)).isEmpty());
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> ambushes.of(listener.getPlayer()).ifPresent(run -> ambushes.leaves(run, listener.getPlayer())));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ambushes.running.clear();
            ambushes.strays.clear();
        });
    }

    /** The installed ones, for tests. */
    public static Ambushes ambushes() {
        return installed;
    }

    /** Who has stopped this player, for tests. */
    public Optional<Boss> before(ServerPlayer player) {
        return of(player).map(run -> run.boss);
    }

    /** What part of it the player is in, for tests: {@code FIGHT} and so on. */
    public Optional<String> phase(ServerPlayer player) {
        return of(player).map(run -> run.phase.name());
    }

    private Optional<Running> of(Entity entity) {
        for (Running run : running) if (run.boss == entity || entity instanceof ServerPlayer player && run.players.contains(player)) return Optional.of(run);
        return Optional.empty();
    }

    private void tick(MinecraftServer server) {
        strays.forEach(Entity::discard);
        strays.clear();
        for (Running run : List.copyOf(running)) step(run);
        if (server.getTickCount() % EVERY_TICKS != 0 || server.overworld().getDifficulty() == Difficulty.PEACEFUL) return;
        for (ServerPlayer player : server.overworld().players()) {
            String id = waiting(player).orElse(null);
            Ambush plan = id == null ? null : files.get(RpgIds.id(id)).orElse(null);
            if (plan == null || !comesAlong(player, plan)) continue;
            List<ServerPlayer> together = new ArrayList<>(List.of(player));
            server.overworld().players().stream().filter(other -> other != player && other.distanceTo(player) <= TOGETHER && waiting(other).filter(id::equals).isPresent())
                    .forEach(together::add);
            begin(together, id, plan, ahead(player, plan));
        }
    }

    /** Which ambush this player could walk into now. */
    private Optional<String> waiting(ServerPlayer player) {
        if (!player.isAlive() || !player.gameMode.isSurvival() || of(player).isPresent()) return Optional.empty();
        return story.get().flatMap(s -> s.ambush(player));
    }

    private boolean comesAlong(ServerPlayer player, Ambush plan) {
        ServerLevel level = player.level();
        if (!player.onGround() || Goblins.isSafe(level, player.getX(), player.getZ())) return false;
        if (trails.along(level.getServer(), plan.trail(), player.getX(), player.getZ(), OFF_ROAD).orElse(-1) >= plan.at()) return true;
        return npcs.get().flatMap(n -> n.column(level.getServer(), plan.rescue().npc()))
                .filter(gate -> Math.hypot(gate.getX() - player.getX(), gate.getZ() - player.getZ()) <= AROUND_THE_GATE).isPresent();
    }

    /** Which way the player goes: along the road, as far as it can be told. */
    private Vec3 ahead(ServerPlayer player, Ambush plan) {
        MinecraftServer server = player.level().getServer();
        int along = trails.along(server, plan.trail(), player.getX(), player.getZ(), OFF_ROAD).orElse(-1);
        return (along < 0 ? Optional.<BlockPos>empty() : trails.column(server, plan.trail(), along + 20, 0))
                .map(at -> new Vec3(at.getX() + 0.5 - player.getX(), 0, at.getZ() + 0.5 - player.getZ()))
                .filter(way -> way.length() > 1).orElseGet(() -> Vec3.directionFromRotation(0, player.getYRot())).normalize();
    }

    /**
     * Stops these players, who stand together. The first is whom it is about. False if there is no such boss.
     *
     * @param ahead which way they were going, on the ground and of length 1
     */
    public boolean begin(List<ServerPlayer> players, String id, Ambush plan, Vec3 ahead) {
        ServerPlayer first = players.getFirst();
        ServerLevel level = first.level();
        Bosses.Kind kind = plan.kind().orElse(null);
        if (kind == null) return false;
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        BlockPos middle = ground(level, first.position().add(ahead.scale(AHEAD)), first.blockPosition());
        BlockPos from = ground(level, Vec3.atBottomCenterOf(middle).add(side.scale(BESIDE)), middle);
        if (!level.noCollision(Bosses.type(kind).getSpawnAABB(Vec3.atBottomCenterOf(from)))) from = middle;
        Boss boss = Bosses.type(kind).create(level, null, from, EntitySpawnReason.EVENT, false, false);
        if (boss == null) return false;
        Running run = new Running(id, plan, players, boss);
        // First, so that nothing is taken for a stray as it joins the world.
        running.add(run);
        boss.addTag(TAG);
        boss.setHomeTo(middle, Bosses.plan(boss.getType()).arena());
        face(boss, first);
        boss.makeEntrance(ENTRANCE_TICKS);
        level.addFreshEntity(boss);
        for (int i = 0; i < plan.count(); i++) {
            double off = (i / 2 + 1) * 2.5 * (i % 2 == 0 ? 1 : -1);
            BlockPos at = ground(level, first.position().subtract(ahead.scale(7)).add(side.scale(off)), first.blockPosition());
            if (!(BuiltInRegistries.ENTITY_TYPE.getValue(plan.men()).create(level, null, at, EntitySpawnReason.EVENT, false, false) instanceof Mob man)) continue;
            // They watch their chief win, and nothing hurts them.
            man.removeAllGoals(goal -> true);
            man.setPersistenceRequired();
            man.addTag(TAG);
            face(man, first);
            run.around.add(man);
            boss.join(man);
            level.addFreshEntity(man);
        }
        for (ServerPlayer player : players) {
            player.stopRiding();
            Titles.show(player, boss.getDisplayName().copy().withStyle(ChatFormatting.RED), Optional.empty(), 40);
            speak(player, boss, plan.stops());
        }
        return true;
    }

    private static void face(LivingEntity who, Entity at) {
        float yaw = yaw(who.position(), at.position());
        who.snapTo(who.getX(), who.getY(), who.getZ(), yaw, 0);
        who.setYHeadRot(yaw);
        who.setYBodyRot(yaw);
    }

    private static float yaw(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
    }

    /** The ground of a column, or the height beside it where it is far off: a tree stands there, or a hole. */
    private static BlockPos ground(ServerLevel level, Vec3 column, BlockPos beside) {
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(column));
        return Math.abs(at.getY() - beside.getY()) <= 4 ? at : at.atY(beside.getY());
    }

    private int speak(ServerPlayer player, LivingEntity speaker, String text) {
        return voices.get().map(voice -> voice.speak(player, speaker, Component.translatable(text))).orElse(LINE_TICKS);
    }

    /** Neither the player nor the boss dies of it. Always true: it is over either way. */
    private Boolean wouldFall(Running run, LivingEntity entity) {
        entity.setHealth(entity instanceof Boss ? entity.getMaxHealth() / 2 : 1);
        if (run.phase == Phase.FIGHT) run.turn(Phase.CLOSING);
        return true;
    }

    private void leaves(Running run, ServerPlayer player) {
        if (run.phase != Phase.FIGHT) recover(run, player);
        run.players.remove(player);
        if (run.players.isEmpty()) end(run);
    }

    /** Takes all of it away. Whoever is still in it meets them again. */
    private void end(Running run) {
        running.remove(run);
        away(run);
    }

    private static void away(Running run) {
        run.boss.discard();
        run.around.forEach(Entity::discard);
        run.around.clear();
    }

    private static void recover(Running run, ServerPlayer player) {
        Optional.ofNullable(run.held.remove(player.getUUID())).ifPresent(slot -> hold(player, slot));
        player.removeEffect(MobEffects.SLOWNESS);
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.resetFallDistance();
    }

    private void step(Running run) {
        boolean before = run.phase.compareTo(Phase.DARK) < 0;
        for (ServerPlayer player : List.copyOf(run.players)) {
            if (!player.isAlive() || player.isRemoved() || before && player.level() != run.boss.level() || !player.gameMode.isSurvival()) leaves(run, player);
        }
        if (!running.contains(run)) return;
        if (before && !run.boss.isAlive()) {
            end(run);
            return;
        }
        ServerPlayer first = run.players.getFirst();
        run.into++;
        for (Entity one : run.around) if (one instanceof Mob man) man.getLookControl().setLookAt(first, 30, 30);
        switch (run.phase) {
            case FIGHT -> {
                follow(run, first);
                if (run.into >= ENTRANCE_TICKS + run.plan.seconds() * 20) run.turn(Phase.CLOSING);
            }
            case CLOSING -> {
                follow(run, first);
                boolean near = run.boss.distanceTo(first) <= NEAR && Math.abs(run.boss.getY() - first.getY()) < 1.5;
                if (!near && run.into >= CLOSING_TICKS) stepBefore(run.boss, first);
                if ((near || run.into >= CLOSING_TICKS) && !run.boss.entering()) {
                    run.boss.finish(first);
                    run.players.forEach(player -> player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 400, 6, false, false, false)));
                    run.turn(Phase.BLOW);
                }
            }
            case BLOW -> {
                if (run.into < Boss.FINISH_STRIKE) return;
                run.players.forEach(player -> disarm(run, player));
                run.nextLine = 25;
                run.turn(Phase.WORDS);
            }
            case WORDS -> {
                run.players.forEach(Ambushes::emptyHand);
                if (run.into < run.nextLine) return;
                if (run.said < run.plan.wins().size()) {
                    String line = run.plan.wins().get(run.said++);
                    run.players.forEach(player -> speak(player, run.boss, line));
                    run.nextLine = run.into + LINE_TICKS;
                } else {
                    run.players.forEach(player -> shout(player, run.plan.rescue()));
                    run.turn(Phase.DARK);
                }
            }
            case DARK -> {
                run.players.forEach(Ambushes::emptyHand);
                if (run.into == 15) run.players.forEach(player -> Fades.show(player, DARKENS, DARK, LIGHTENS));
                if (run.into < 15 + DARKENS + 3) return;
                away(run);
                for (ServerPlayer player : run.players) {
                    bring(player, run.plan.rescue());
                    recover(run, player);
                    RpgEvents.post(new Ambushed(player, run.id));
                }
                run.turn(Phase.WAKES);
            }
            case WAKES -> {
                // Whoever found them speaks first, as soon as they see again.
                if (run.into < DARK + LIGHTENS - 5) return;
                run.players.removeIf(player -> npcs.get().filter(n -> n.talk(player, run.plan.rescue().npc())).isPresent());
                if (run.players.isEmpty() || run.into > DARK + LIGHTENS + 60) running.remove(run);
            }
        }
    }

    /** It fights wherever the player goes, and runs when they do. */
    private static void follow(Running run, ServerPlayer player) {
        if (run.boss.entering()) return;
        if (run.into % 10 == 0) run.boss.setHomeTo(player.blockPosition(), run.boss.getHomeRadius());
        var speed = run.boss.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean far = run.boss.distanceTo(player) > FAR;
        if (far != speed.hasModifier(CHASE.id())) {
            if (far) speed.addTransientModifier(CHASE);
            else speed.removeModifier(CHASE.id());
        }
    }

    private static void stepBefore(Boss boss, ServerPlayer player) {
        Vec3 way = boss.position().subtract(player.position()).multiply(1, 0, 1);
        way = way.length() < 0.1 ? Vec3.directionFromRotation(0, player.getYRot()) : way.normalize();
        Vec3 at = player.position().add(way.scale(2.2));
        if (!boss.level().noCollision(boss.getType().getSpawnAABB(at))) at = player.position();
        boss.teleportTo(at.x, at.y, at.z);
    }

    /** The blow meets the sword, right where the crack is. */
    private static void disarm(Running run, ServerPlayer player) {
        ServerLevel level = player.level();
        Vec3 from = run.boss.position();
        Vec3 off = player.position().subtract(from).multiply(1, 0, 1);
        off = off.length() < 0.1 ? run.boss.getForward().multiply(1, 0, 1).normalize() : off.normalize();
        Vec3 hand = player.getEyePosition().subtract(off.scale(0.4)).add(0, -0.4, 0);
        level.playSound(null, hand.x, hand.y, hand.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 1.7F);
        level.sendParticles(ParticleTypes.CRIT, hand.x, hand.y, hand.z, 40, 0.2, 0.2, 0.2, 0.6);
        MoveCues.BROKEN.play(player, hand);
        // Over the boss's shoulder: where the player is looking.
        Vec3 away = off.yRot(2.5F).scale(0.24);
        sword(player).ifPresent(sword -> {
            ItemEntity flying = new ItemEntity(level, hand.x, hand.y, hand.z, sword, away.x, 0.48, away.z);
            flying.setNeverPickUp();
            flying.addTag(TAG);
            run.around.add(flying);
            level.addFreshEntity(flying);
        });
        run.held.put(player.getUUID(), player.getInventory().getSelectedSlot());
        emptyHand(player);
        player.setHealth(Math.min(player.getHealth(), 2));
        // Far enough to see all of it.
        player.setDeltaMovement(off.scale(1.4).add(0, 0.3, 0));
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }

    /** What is seen of the player's sword: a picture of it. They keep the real one. */
    private static Optional<ItemStack> sword(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ItemMarks.classWeapon(stack).isEmpty()) continue;
            ItemStack picture = new ItemStack(stack.getItem());
            Optional.ofNullable(stack.get(DataComponents.ITEM_MODEL)).ifPresent(model -> picture.set(DataComponents.ITEM_MODEL, model));
            return Optional.of(picture);
        }
        return Optional.empty();
    }

    /** Their hand is empty until they wake, if they have a slot for that. */
    private static void emptyHand(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        if (inventory.getSelectedItem().isEmpty()) return;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (!inventory.getItem(slot).isEmpty()) continue;
            hold(player, slot);
            return;
        }
    }

    private static void hold(ServerPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
        player.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }

    /** Somebody is coming. They are not there yet, so it is only heard. */
    private static void shout(ServerPlayer player, Ambush.Rescue rescue) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value(), SoundSource.NEUTRAL, 0.6F, 1);
        player.sendSystemMessage(Component.translatable("message.rpgmod.scene.said", Component.translatable("npc.rpgmod." + rescue.npc()), Component.translatable(rescue.shouts()))
                .withStyle(ChatFormatting.GRAY));
    }

    /** Puts them where they wake. In a world without that place they wake where they are. */
    private void bring(ServerPlayer player, Ambush.Rescue rescue) {
        MinecraftServer server = player.level().getServer();
        PlaceLookup.Anchor anchor = places.anchor(server, rescue.place()).orElse(null);
        if (anchor == null) return;
        ServerLevel level = server.overworld();
        BlockPos column = anchor.column(rescue.dx(), rescue.dz());
        level.getChunk(column);
        BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        player.stopRiding();
        player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), anchor.yaw(rescue.yaw()), 0, true);
        player.setDeltaMovement(Vec3.ZERO);
    }
}

package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.Arrays;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/**
 * The class armor (decision 0096), server only. Each piece climbs by itself, never fails, and helps while it is worn: the
 * helmet with health, the other two against blows.
 */
public final class ArmorSmithing {
    private static final Identifier MODIFIER = RpgIds.id("armor");

    private final DataFolder<ArmorTrack> tracks = DataFolders.register("armor", (id, json) -> ArmorTrack.parse(json), (files, problem) -> files.forEach((file, track) -> {
        if (!DataFolders.has("classes", file)) problem.accept(file + " is for a class that does not exist");
        track.when().check(text -> problem.accept(file + " when " + text));
        track.pieces().forEach((piece, part) -> Smithing.check(part, file + " " + piece.getSerializedName(), problem));
    }));

    public ArmorSmithing() {
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> showOnItems(player));
    }

    public Optional<ArmorTrack> trackOf(ServerPlayer player) {
        return profile(player).classId().flatMap(classId -> tracks.get(RpgIds.id(classId)));
    }

    public Smithable piece(Piece piece) {
        if (!piece.armor()) throw new IllegalArgumentException(piece + " is no armor");
        return new Part(piece);
    }

    public WeaponState state(ServerPlayer player, Piece piece) {
        return profile(player).section(ArmorState.SECTION).of(piece);
    }

    /** The grade of the whole set, which is that of its lowest piece (decision 0076): 1 for E, 0 without a class. */
    public int grade(ServerPlayer player) {
        ArmorState state = profile(player).section(ArmorState.SECTION);
        return trackOf(player).map(track -> 1 + track.pieces().keySet().stream().mapToInt(piece -> state.of(piece).tier()).min().orElseThrow()).orElse(0);
    }

    /** Which piece of this class's armor an item is. */
    private static Optional<Piece> pieceOf(ItemStack stack, String classId) {
        if (stack.isEmpty() || ItemMarks.classArmor(stack).filter(classId::equals).isEmpty()) return Optional.empty();
        Equippable goes = stack.get(DataComponents.EQUIPPABLE);
        return goes == null ? Optional.empty() : Arrays.stream(Piece.values()).filter(piece -> piece.armor() && piece.slot() == goes.slot()).findFirst();
    }

    private boolean worn(ServerPlayer player, Piece piece) {
        return profile(player).classId().flatMap(classId -> pieceOf(player.getItemBySlot(piece.slot()), classId)).isPresent();
    }

    /** Whether every piece of the class armor is on. */
    public boolean wornWhole(ServerPlayer player) {
        return trackOf(player).filter(track -> track.pieces().keySet().stream().allMatch(piece -> worn(player, piece))).isPresent();
    }

    /** Percent of this that the worn pieces give together. */
    public double worn(ServerPlayer player, Gives gives) {
        ArmorTrack track = trackOf(player).orElse(null);
        if (track == null) return 0;
        ArmorState state = profile(player).section(ArmorState.SECTION);
        double all = 0;
        for (var each : track.pieces().entrySet()) {
            if (each.getKey().gives() == gives && worn(player, each.getKey())) all += each.getValue().amount(state.of(each.getKey()));
        }
        return all;
    }

    /** What is left of a blow. What goes past armor in the game, such as a fall, goes past this too. */
    public float blunt(ServerPlayer player, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) return amount;
        double less = worn(player, Gives.PROTECTION);
        return less == 0 ? amount : (float) (amount * (1 - less / 100));
    }

    /** Makes every piece the player carries show their own state, and puts on them what the worn ones give. */
    public void showOnItems(ServerPlayer player) {
        PlayerProfile profile = profile(player);
        Inventory inventory = player.getInventory();
        ArmorTrack track = trackOf(player).orElse(null);
        if (track != null) {
            ArmorState state = profile.section(ArmorState.SECTION);
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                pieceOf(stack, profile.classId().orElseThrow()).ifPresent(piece -> ArmorItem.show(stack, piece, track.pieces().get(piece), state.of(piece)));
            }
        }
        putHealth(player, worn(player, Gives.HEALTH) / 100);
    }

    /** Saved with the player, as what they have grown is: without it their health would be cut on every join. More of it is there to use at once. */
    private static void putHealth(ServerPlayer player, double share) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        AttributeModifier now = health.getModifier(MODIFIER);
        if (share == (now == null ? 0 : now.amount())) return;
        float before = player.getMaxHealth();
        if (share == 0) health.removeModifier(MODIFIER);
        else health.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER, share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        float more = player.getMaxHealth() - before;
        if (!player.isAlive()) return;
        // Taken off, it must not leave more than fits; put on again and again, it must not heal.
        if (more < 0) player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
        else if (player.getHealth() >= before) player.setHealth(player.getMaxHealth());
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private final class Part implements Smithable {
        private final Piece piece;

        Part(Piece piece) {
            this.piece = piece;
        }

        @Override
        public Optional<ArmorTrack.Part> ladder(ServerPlayer player) {
            return trackOf(player).map(track -> track.pieces().get(piece));
        }

        @Override
        public WeaponState state(ServerPlayer player) {
            return ArmorSmithing.this.state(player, piece);
        }

        @Override
        public Optional<ItemStack> item(ServerPlayer player) {
            String classId = profile(player).classId().orElse(null);
            if (classId == null) return Optional.empty();
            ItemStack worn = player.getItemBySlot(piece.slot());
            if (pieceOf(worn, classId).isPresent()) return Optional.of(worn);
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (pieceOf(stack, classId).filter(piece::equals).isPresent()) return Optional.of(stack);
            }
            return Optional.empty();
        }

        @Override
        public void show(ServerPlayer player, ItemStack stack, WeaponState state) {
            ladder(player).ifPresent(part -> ArmorItem.show(stack, piece, part, state));
        }

        @Override
        public Optional<String> closed(ServerPlayer player) {
            return trackOf(player).filter(track -> !track.when().test(player)).map(ArmorTrack::message);
        }

        @Override
        public Smithing.Outcome check(ServerPlayer player, int toLevel) {
            ArmorTrack.Part part = ladder(player).orElse(null);
            if (part == null) return Smithing.Outcome.NO_CLASS;
            WeaponState state = state(player);
            SmithingTrack.Tier tier = part.tier(state);
            if (closed(player).isPresent()) return Smithing.Outcome.LOCKED;
            if (state.level() >= tier.maxLevel()) return Smithing.Outcome.MAX_LEVEL;
            if (toLevel != state.level() + 1) return Smithing.Outcome.OUT_OF_DATE;
            return check(player, tier.next(state.level()).cost());
        }

        @Override
        public Smithing.Outcome checkBreakthrough(ServerPlayer player, int toTier) {
            ArmorTrack.Part part = ladder(player).orElse(null);
            if (part == null) return Smithing.Outcome.NO_CLASS;
            WeaponState state = state(player);
            SmithingTrack.Tier tier = part.tier(state);
            if (toTier != state.tier() + 1 || state.level() < tier.maxLevel()) return Smithing.Outcome.OUT_OF_DATE;
            SmithingTrack.Breakthrough way = tier.breakthrough().orElse(null);
            if (way == null) return Smithing.Outcome.MAX_LEVEL;
            if (closed(player).isPresent() || way.when().filter(when -> !when.test(player)).isPresent()) return Smithing.Outcome.LOCKED;
            return check(player, way.cost());
        }

        private Smithing.Outcome check(ServerPlayer player, SmithingTrack.Cost cost) {
            if (item(player).isEmpty()) return Smithing.Outcome.NO_ARMOR;
            return Payment.possible(player, cost) ? Smithing.Outcome.DONE : Smithing.Outcome.NOT_ENOUGH;
        }

        @Override
        public Smithing.Outcome smith(ServerPlayer player, int toLevel) {
            Smithing.Outcome outcome = check(player, toLevel);
            if (outcome != Smithing.Outcome.DONE) return outcome;
            WeaponState state = state(player);
            pay(player, ladder(player).orElseThrow().tier(state).next(toLevel - 1).cost(), new WeaponState(state.tier(), toLevel, false));
            GrowthVfx.send(player, GrowthEffect.Kind.ENHANCE, GrowthVfx.gradeColor(state.tier()), "");
            return outcome;
        }

        @Override
        public Smithing.Outcome breakThrough(ServerPlayer player, int toTier) {
            Smithing.Outcome outcome = checkBreakthrough(player, toTier);
            if (outcome != Smithing.Outcome.DONE) return outcome;
            pay(player, ladder(player).orElseThrow().tier(state(player)).breakthrough().orElseThrow().cost(), new WeaponState(toTier, 0, false));
            GrowthVfx.send(player, GrowthEffect.Kind.BREAKTHROUGH, GrowthVfx.gradeColor(toTier), "");
            return outcome;
        }

        private void pay(ServerPlayer player, SmithingTrack.Cost cost, WeaponState raised) {
            Payment.pay(player, cost, p -> p.withSection(ArmorState.SECTION, p.section(ArmorState.SECTION).with(piece, raised)));
            showOnItems(player);
        }

        @Override
        public void set(ServerPlayer player, WeaponState state) {
            PlayerProfiles.of(player.level().getServer()).update(player.getUUID(),
                    p -> p.withSection(ArmorState.SECTION, p.section(ArmorState.SECTION).with(piece, state)));
            showOnItems(player);
        }
    }
}

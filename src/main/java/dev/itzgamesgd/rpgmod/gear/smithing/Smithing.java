package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;

/**
 * The smithing rules (decision 0021), server only. The window, the smith and the commands all go through
 * {@link #smith}, which checks everything again and pays and raises in one go.
 */
public final class Smithing implements WeaponLookup {
    /** The unlock a player gets when their weapon reaches the last step. It opens the fight that leads to breakthrough. */
    public static final String MAX_UNLOCK = "weapon_max";

    /** The player has raised their weapon at least once; quests wait for it (decision 0043). */
    public static final String SMITHED_UNLOCK = "weapon_smithed";

    public enum Outcome {
        /** Paid, and the weapon is one level higher. */
        DONE,
        /** Has not picked a class, or the class has no smithing file. */
        NO_CLASS,
        /** The class weapon is not on the player. */
        NO_WEAPON,
        MAX_LEVEL,
        /** Something else has to be done before the breakthrough; the track says what. */
        LOCKED,
        NOT_ENOUGH,
        /** The request was for another step than the next one: a second click, or a window that showed old values. */
        OUT_OF_DATE;

        /** How it is written in translation keys and in what the window is sent. */
        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Component message() {
            return Component.translatable("message.rpgmod.smith." + key());
        }
    }

    /** The color of the stone that cracks it. */
    private static final DustParticleOptions VIOLET = new DustParticleOptions(0xB05CFF, 1.4F);

    private final DataFolder<SmithingTrack> tracks = DataFolders.register("smithing",
            (id, json) -> SmithingTrack.parse(json), Smithing::check);

    /** The item model something, such as a rune, gives a player's weapon, if anything does. */
    private final Function<ServerPlayer, Optional<Identifier>> looks;
    /** Translation key of the enchant on a player's weapon, if any. */
    private final Function<ServerPlayer, Optional<String>> enchants;

    public Smithing(Function<ServerPlayer, Optional<Identifier>> looks, Function<ServerPlayer, Optional<String>> enchants) {
        this.looks = looks;
        this.enchants = enchants;
        Rules.effect("rpgmod:crack_weapon", fields -> ctx -> crack(ctx.player()));
        Rules.effect("rpgmod:reach_weapon", fields -> {
            int tier = fields.whole("tier", 0, 100), level = fields.whole("level", 0, 100);
            return ctx -> reach(ctx.player(), tier, level);
        });
        Rules.condition("rpgmod:weapon_at_least", fields -> new WeaponAtLeast(this, fields.whole("tier", 0, 100), fields.whole("level", 0, 100)));
    }

    static void check(SortedMap<Identifier, SmithingTrack> files, Consumer<String> problem) {
        files.forEach((file, track) -> {
            if (!DataFolders.has("classes", file)) problem.accept(file + " is for a class that does not exist");
            for (SmithingTrack.Tier tier : track.tiers()) {
                for (int level = 0; level < tier.maxLevel(); level++) {
                    String where = file + " " + tier.name() + " +" + (level + 1);
                    check(tier.next(level).cost(), where, problem);
                    tier.next(level).opens().filter(id -> !DataFolders.has("techniques", RpgIds.id(id))).ifPresent(id -> problem.accept(where + " opens unknown technique " + id));
                }
                tier.breakthrough().ifPresent(way -> {
                    check(way.cost(), file + " " + tier.name() + " breakthrough", problem);
                    way.when().ifPresent(when -> when.check(text -> problem.accept(file + " " + tier.name() + " breakthrough " + text)));
                });
            }
        });
    }

    private static void check(SmithingTrack.Cost cost, String where, Consumer<String> problem) {
        cost.materials().keySet().stream().filter(id -> !Materials.exists(id)).forEach(id -> problem.accept(where + " needs unknown material " + id));
        cost.money().keySet().stream().filter(id -> !Currencies.exists(id)).forEach(id -> problem.accept(where + " needs unknown currency " + id));
    }

    public Optional<SmithingTrack> track(String classId) {
        return tracks.get(RpgIds.id(classId));
    }

    /** The track of the player's own class. */
    public Optional<SmithingTrack> trackOf(ServerPlayer player) {
        return profile(player).classId().flatMap(this::track);
    }

    /** The player's own class weapon, if they carry it. */
    public Optional<ItemStack> weapon(ServerPlayer player) {
        return profile(player).classId().flatMap(classId -> weapon(player.getInventory(), classId));
    }

    /** The same, if it is in their main hand. */
    public Optional<ItemStack> held(ServerPlayer player) {
        ItemStack hand = player.getMainHandItem();
        return profile(player).classId().filter(classId -> ItemMarks.classWeapon(hand).filter(classId::equals).isPresent()).map(classId -> hand);
    }

    /** With the player's own 1, as the item's tooltip counts it. */
    static double attack(ItemStack weapon) {
        return weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
    }

    @Override
    public Optional<Weapon> of(ServerPlayer player) {
        return trackOf(player).flatMap(track -> weapon(player).map(item -> new Weapon(item, state(player).level(), track.tier(state(player)).maxLevel(), attack(item))));
    }

    @Override
    public List<String> techniques(ServerPlayer player) {
        return trackOf(player).map(track -> track.opened(state(player))).orElse(List.of());
    }

    public WeaponState state(ServerPlayer player) {
        return profile(player).section(WeaponState.SECTION);
    }

    /** The highest grade of rune the player's weapon can carry. */
    public int runeGrade(ServerPlayer player) {
        return trackOf(player).map(track -> track.tier(state(player)).runeGrade()).orElse(0);
    }

    /** What {@link #smith} would do right now, without doing it. */
    public Outcome check(ServerPlayer player, int toLevel) {
        SmithingTrack track = trackOf(player).orElse(null);
        if (track == null) return Outcome.NO_CLASS;
        WeaponState weapon = state(player);
        SmithingTrack.Tier tier = track.tier(weapon);
        if (weapon.level() >= tier.maxLevel()) return Outcome.MAX_LEVEL;
        if (toLevel != weapon.level() + 1) return Outcome.OUT_OF_DATE;
        return check(player, tier.next(weapon.level()).cost());
    }

    /** What {@link #breakThrough} would do right now, without doing it. */
    public Outcome checkBreakthrough(ServerPlayer player, int toTier) {
        SmithingTrack track = trackOf(player).orElse(null);
        if (track == null) return Outcome.NO_CLASS;
        WeaponState weapon = state(player);
        SmithingTrack.Tier tier = track.tier(weapon);
        if (toTier != weapon.tier() + 1 || weapon.level() < tier.maxLevel()) return Outcome.OUT_OF_DATE;
        SmithingTrack.Breakthrough way = tier.breakthrough().orElse(null);
        if (way == null) return Outcome.MAX_LEVEL;
        if (way.when().filter(when -> !when.test(player)).isPresent()) return Outcome.LOCKED;
        return check(player, way.cost());
    }

    private Outcome check(ServerPlayer player, SmithingTrack.Cost cost) {
        if (weapon(player).isEmpty()) return Outcome.NO_WEAPON;
        PlayerProfile profile = profile(player);
        boolean paid = cost.money().entrySet().stream().allMatch(m -> profile.money(m.getKey()) >= m.getValue())
                && cost.materials().entrySet().stream().allMatch(m -> Materials.count(player, m.getKey()) >= m.getValue());
        return paid ? Outcome.DONE : Outcome.NOT_ENOUGH;
    }

    /**
     * Pays for one step and raises the weapon to {@code toLevel}. Anything but {@link Outcome#DONE} changes nothing.
     * Naming the level makes two quick clicks count once: the second still asks for the level just reached.
     */
    public Outcome smith(ServerPlayer player, int toLevel) {
        Outcome outcome = check(player, toLevel);
        if (outcome != Outcome.DONE) return outcome;
        WeaponState weapon = state(player);
        SmithingTrack.Tier tier = trackOf(player).orElseThrow().tier(weapon);
        pay(player, tier.next(toLevel - 1).cost(), new WeaponState(weapon.tier(), toLevel, false), toLevel == tier.maxLevel() ? Optional.of(MAX_UNLOCK) : Optional.empty());
        GrowthVfx.send(player, GrowthEffect.Kind.ENHANCE, GrowthVfx.gradeColor(weapon.tier()), "");
        tier.next(toLevel - 1).opens().ifPresent(id -> Notices.card(player, Notice.Look.LESSON,
                Component.translatable("message.rpgmod.technique.learned", Component.translatable("technique.rpgmod." + id)), Component.translatable("technique.rpgmod." + id + ".about")));
        return outcome;
    }

    /** Pays for the way to the next tier, where the weapon starts again at +0 and is no weaker for it. Named like a step, for the same reason. */
    public Outcome breakThrough(ServerPlayer player, int toTier) {
        Outcome outcome = checkBreakthrough(player, toTier);
        if (outcome != Outcome.DONE) return outcome;
        SmithingTrack.Tier tier = trackOf(player).orElseThrow().tier(state(player));
        pay(player, tier.breakthrough().orElseThrow().cost(), new WeaponState(toTier, 0, false), Optional.empty());
        GrowthVfx.send(player, GrowthEffect.Kind.BREAKTHROUGH, GrowthVfx.gradeColor(toTier), "");
        return outcome;
    }

    private void pay(ServerPlayer player, SmithingTrack.Cost cost, WeaponState raised, Optional<String> unlock) {
        cost.materials().forEach((id, count) -> Materials.take(player, id, count));
        change(player, p -> {
            PlayerProfile paid = p.withSection(WeaponState.SECTION, raised);
            for (Map.Entry<String, Integer> money : cost.money().entrySet()) paid = paid.addMoney(money.getKey(), -money.getValue());
            return unlock.map(paid::withUnlock).orElse(paid);
        });
    }

    /** Smiths the weapon up to there step by step, for whatever of the price the player has: who skips a part of the story has not hunted for it (decision 0080). */
    void reach(ServerPlayer player, int tier, int level) {
        SmithingTrack track = trackOf(player).orElse(null);
        while (track != null) {
            WeaponState weapon = state(player);
            SmithingTrack.Tier at = track.tier(weapon);
            boolean through = weapon.tier() < tier;
            if (!through && (weapon.tier() > tier || weapon.level() >= level)) return;
            if (weapon.level() < at.maxLevel()) {
                payWhatThereIs(player, at.next(weapon.level()).cost(), new WeaponState(weapon.tier(), weapon.level() + 1, false),
                        weapon.level() + 1 == at.maxLevel() ? Optional.of(MAX_UNLOCK) : Optional.empty());
            } else if (through && at.breakthrough().isPresent()) {
                payWhatThereIs(player, at.breakthrough().get().cost(), new WeaponState(weapon.tier() + 1, 0, false), Optional.empty());
            } else {
                return;
            }
        }
    }

    private void payWhatThereIs(ServerPlayer player, SmithingTrack.Cost cost, WeaponState raised, Optional<String> unlock) {
        PlayerProfile profile = profile(player);
        Map<String, Integer> money = new HashMap<>(), materials = new HashMap<>();
        cost.money().forEach((id, amount) -> money.put(id, Math.min(amount, profile.money(id))));
        cost.materials().forEach((id, count) -> materials.put(id, Math.min(count, Materials.count(player, id))));
        pay(player, new SmithingTrack.Cost(money, materials), raised, unlock);
    }

    /** What the forest story does to the weapon, seen and heard (decision 0058). The next smithing mends it. */
    private void crack(ServerPlayer player) {
        WeaponState weapon = state(player);
        if (weapon.cracked() || trackOf(player).isEmpty()) return;
        set(player, new WeaponState(weapon.tier(), weapon.level(), true));
        if (Notices.quiet(player)) return;
        Notices.large(player, Notice.Look.DANGER, 80, Component.translatable("message.rpgmod.smith.cracks"), Component.translatable("message.rpgmod.smith.cracks.below"));
        ServerLevel level = player.level();
        // Loud enough to be told from the fight it happens in (decision 0079).
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 1.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.4F, 0.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.6F, 0.7F);
        // Where the blade is held up in front of them.
        Vec3 blade = player.getEyePosition().add(player.getLookAngle().scale(1.3)).add(Vec3.directionFromRotation(0, player.getYRot() + 90).scale(0.45)).add(0, -0.25, 0);
        weapon(player).ifPresent(item -> level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(item)),
                blade.x, blade.y, blade.z, 24, 0.12, 0.25, 0.12, 0.12));
        level.sendParticles(VIOLET, blade.x, blade.y, blade.z, 40, 0.25, 0.4, 0.25, 0);
        level.sendParticles(ParticleTypes.CRIT, blade.x, blade.y, blade.z, 24, 0.1, 0.2, 0.1, 0.5);
    }

    /** Sets what the weapon has come to without paying. */
    public void set(ServerPlayer player, WeaponState weapon) {
        change(player, p -> p.withSection(WeaponState.SECTION, weapon));
    }

    /** Makes every class weapon the player carries show their own state. */
    public void showOnItems(ServerPlayer player) {
        PlayerProfile profile = profile(player);
        // Here, so that it is also true of whoever did it before there was such an unlock.
        WeaponState state = profile.section(WeaponState.SECTION);
        if (state.tier() + state.level() > 0 && !profile.unlocks().contains(SMITHED_UNLOCK)) {
            PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withUnlock(SMITHED_UNLOCK));
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            ItemMarks.classWeapon(stack).ifPresent(classId -> track(classId).ifPresent(track -> {
                boolean own = profile.classId().filter(classId::equals).isPresent();
                if (own) show(player, stack, track, state);
                else WeaponItem.show(stack, track, WeaponState.NEW, Optional.empty(), Optional.empty());
            }));
        }
    }

    /** Makes this item look as the player's weapon would in this state. */
    void show(ServerPlayer player, ItemStack stack, SmithingTrack track, WeaponState state) {
        WeaponItem.show(stack, track, state, looks.apply(player), enchants.apply(player));
    }

    private void change(ServerPlayer player, UnaryOperator<PlayerProfile> change) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), change);
        showOnItems(player);
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static Optional<ItemStack> weapon(Inventory inventory, String classId) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ItemMarks.classWeapon(stack).filter(classId::equals).isPresent()) return Optional.of(stack);
        }
        return Optional.empty();
    }
}

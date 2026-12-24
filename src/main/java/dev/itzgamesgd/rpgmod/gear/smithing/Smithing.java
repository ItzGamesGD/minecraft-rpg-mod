package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.Locale;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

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

    private final DataFolder<SmithingTrack> tracks = DataFolders.register("smithing",
            (id, json) -> SmithingTrack.parse(json), Smithing::check);

    /** What changes the look of a player's weapon, if anything does. */
    private final Function<ServerPlayer, Optional<WeaponLook>> looks;

    public Smithing(Function<ServerPlayer, Optional<WeaponLook>> looks) {
        this.looks = looks;
    }

    static void check(SortedMap<Identifier, SmithingTrack> files, Consumer<String> problem) {
        files.forEach((file, track) -> {
            if (!DataFolders.has("classes", file)) problem.accept(file + " is for a class that does not exist");
            for (int level = 0; level < track.maxLevel(); level++) {
                for (String material : track.next(level).materials().keySet()) {
                    if (!Materials.exists(material)) problem.accept(file + " step " + (level + 1) + " needs unknown material " + material);
                }
            }
        });
    }

    public Optional<SmithingTrack> track(String classId) {
        return tracks.get(RpgIds.id(classId));
    }

    /** The track of the player's own class. */
    public Optional<SmithingTrack> trackOf(ServerPlayer player) {
        return profile(player).classId().flatMap(this::track);
    }

    public int money(ServerPlayer player) {
        return profile(player).money();
    }

    /** The player's own class weapon, if they carry it. */
    public Optional<ItemStack> weapon(ServerPlayer player) {
        return profile(player).classId().flatMap(classId -> weapon(player.getInventory(), classId));
    }

    /** With the player's own 1, as the item's tooltip counts it. */
    static double attack(ItemStack weapon) {
        return weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
    }

    @Override
    public Optional<Weapon> of(ServerPlayer player) {
        return trackOf(player).flatMap(track -> weapon(player).map(item -> new Weapon(item, state(player).level(), track.maxLevel(), attack(item))));
    }

    public WeaponState state(ServerPlayer player) {
        return profile(player).section(WeaponState.SECTION);
    }

    /** What {@link #smith} would do right now, without doing it. */
    public Outcome check(ServerPlayer player, int toLevel) {
        PlayerProfile profile = profile(player);
        SmithingTrack track = profile.classId().flatMap(this::track).orElse(null);
        if (track == null) return Outcome.NO_CLASS;
        WeaponState weapon = profile.section(WeaponState.SECTION);
        if (weapon.level() >= track.maxLevel()) return Outcome.MAX_LEVEL;
        if (toLevel != weapon.level() + 1) return Outcome.OUT_OF_DATE;
        Inventory inventory = player.getInventory();
        if (weapon(inventory, profile.classId().get()).isEmpty()) return Outcome.NO_WEAPON;
        SmithingTrack.Step step = track.next(weapon.level());
        boolean paid = profile.money() >= step.money() && step.materials().entrySet().stream()
                .allMatch(m -> Materials.count(inventory, m.getKey()) >= m.getValue());
        return paid ? Outcome.DONE : Outcome.NOT_ENOUGH;
    }

    /**
     * Pays for one step and raises the weapon to {@code toLevel}. Anything but {@link Outcome#DONE} changes nothing.
     * Naming the level makes two quick clicks count once: the second still asks for the level just reached.
     */
    public Outcome smith(ServerPlayer player, int toLevel) {
        Outcome outcome = check(player, toLevel);
        if (outcome != Outcome.DONE) return outcome;
        SmithingTrack track = profile(player).classId().flatMap(this::track).orElseThrow();
        SmithingTrack.Step step = track.next(toLevel - 1);
        step.materials().forEach((id, count) -> Materials.take(player.getInventory(), id, count));
        change(player, p -> {
            PlayerProfile raised = p.withMoney(p.money() - step.money())
                    .withSection(WeaponState.SECTION, new WeaponState(toLevel, false));
            return toLevel == track.maxLevel() ? raised.withUnlock(MAX_UNLOCK) : raised;
        });
        return outcome;
    }

    /** Cracks the weapon, or sets its level without paying. The forest story cracks it; the rest is for operators. */
    public void set(ServerPlayer player, WeaponState weapon) {
        change(player, p -> p.withSection(WeaponState.SECTION, weapon));
    }

    /** Makes every class weapon the player carries show their own state. */
    public void showOnItems(ServerPlayer player) {
        PlayerProfile profile = profile(player);
        // Here, so that it is also true of whoever did it before there was such an unlock.
        if (profile.section(WeaponState.SECTION).level() > 0 && !profile.unlocks().contains(SMITHED_UNLOCK)) {
            PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withUnlock(SMITHED_UNLOCK));
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            ItemMarks.classWeapon(stack).ifPresent(classId -> track(classId).ifPresent(track -> {
                boolean own = profile.classId().filter(classId::equals).isPresent();
                WeaponItem.show(stack, track, own ? profile.section(WeaponState.SECTION) : WeaponState.NEW, own ? looks.apply(player) : Optional.empty());
            }));
        }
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

package dev.itzgamesgd.rpgmod.combat.classes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;

/**
 * Picking a class (decision 0017): the server checks the pick against the roster, records it in the player's {@link PlayerProfile}
 * and hands out the kit once. Everything a client can do ends here, through {@code /rpgmod class choose <id>}, so a
 * client cannot pick a locked class or get a second kit.
 */
public final class ClassChoice {
    public enum Outcome { CHOSEN, ALREADY_CHOSEN, LOCKED, UNKNOWN }

    /** What a pick did, and the items to hand to the player (the weapon first; empty unless the kit was due). */
    public record Result(Outcome outcome, String classId, List<ItemStack> kit) {
    }

    private final Logger logger;
    private final DataFolder<ClassDefinition> classes = DataFolders.register("classes",
            (id, json) -> ClassDefinition.parse(id.getPath(), json), ClassRoster::check);

    ClassChoice(Logger logger) {
        this.logger = logger;
    }

    public ClassRoster roster() {
        return ClassRoster.of(classes.all().values());
    }

    /** The class the player picked, from their profile. Empty while they have not picked. */
    public Optional<String> classOf(MinecraftServer server, UUID player) {
        return PlayerProfiles.of(server).get(player).classId();
    }

    /** Records the pick if it is allowed and returns the kit to hand out. Does not touch the player's inventory. */
    public Result choose(MinecraftServer server, UUID player, String classId) {
        PlayerProfiles profiles = PlayerProfiles.of(server);
        Optional<String> before = profiles.get(player).classId();
        if (before.isPresent()) return new Result(Outcome.ALREADY_CHOSEN, before.get(), List.of());
        Optional<ClassDefinition> found = roster().get(classId);
        if (found.isEmpty()) return new Result(Outcome.UNKNOWN, classId, List.of());
        ClassDefinition definition = found.get();
        if (!definition.selectable()) return new Result(Outcome.LOCKED, classId, List.of());
        // Build the kit before recording anything, so a broken kit file leaves the player free to try again.
        List<ItemStack> kit = kit(definition, server.registryAccess());
        boolean kitDue = !profiles.get(player).kitGiven();
        profiles.update(player, p -> p.withClass(classId).withKitGiven(true));
        if (!kitDue) kit = List.of();
        logger.info("player {} chose class {} and got {} kit stacks", player, classId, kit.size());
        return new Result(Outcome.CHOSEN, classId, kit);
    }

    /** Forgets a player's pick and starter kit, keeping the rest of their profile. For operators and tests. */
    public boolean reset(MinecraftServer server, UUID player) {
        PlayerProfiles profiles = PlayerProfiles.of(server);
        PlayerProfile before = profiles.get(player);
        if (before.classId().isEmpty() && !before.kitGiven()) return false;
        profiles.update(player, p -> new PlayerProfile(Optional.empty(), false));
        return true;
    }

    /** The class's kit as item stacks: the weapon first, then the other items. */
    static List<ItemStack> kit(ClassDefinition definition, HolderLookup.Provider registries) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        List<ItemStack> stacks = new ArrayList<>();
        definition.weapon().ifPresent(w -> stacks.add(stack(ops, definition.id(), w)));
        for (JsonObject item : definition.items()) stacks.add(stack(ops, definition.id(), item));
        return stacks;
    }

    private static ItemStack stack(RegistryOps<JsonElement> ops, String classId, JsonObject json) {
        return ItemStack.CODEC.parse(ops, json).getOrThrow(error -> new IllegalArgumentException(
                "class " + classId + ": bad kit item " + json + ": " + error));
    }

    /** The class an item is the class weapon of ({@code minecraft:custom_data} {@code {rpgmod: {class_weapon: <id>}}}). */
    public static Optional<String> classWeaponOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Optional.empty();
        return data.copyTag().getCompound("rpgmod").flatMap(tag -> tag.getString("class_weapon"));
    }
}

package dev.itzgamesgd.rpgmod.combat.classes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.core.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.PlayerProfiles;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;

/**
 * Picking a class (decision 0016): the server checks the pick against the roster, records it in the player's {@link PlayerProfile}
 * and hands out the kit once. Everything a client can do ends here, through {@code /rpgmod class choose <id>}, so a
 * client cannot pick a locked class or get a second kit.
 */
public final class ClassChoice {
    static final String FOLDER = "classes";

    public enum Outcome { CHOSEN, ALREADY_CHOSEN, LOCKED, UNKNOWN }

    /** What a pick did, and the items to hand to the player (the weapon first; empty unless the kit was due). */
    public record Result(Outcome outcome, String classId, List<ItemStack> kit) {
    }

    private final Logger logger;
    private volatile ClassRoster roster = ClassRoster.EMPTY;

    ClassChoice(Logger logger) {
        this.logger = logger;
    }

    void reload(ResourceManager resources) {
        Map<String, JsonElement> files = new LinkedHashMap<>();
        List<String> unreadable = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> entry : resources.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier file = entry.getKey();
            String path = file.getPath();
            String id = path.substring(FOLDER.length() + 1, path.length() - ".json".length());
            try (Reader reader = entry.getValue().openAsReader()) {
                files.put(id, JsonParser.parseReader(reader));
            } catch (Exception e) {
                unreadable.add(file + ": " + e.getMessage());
            }
        }
        ClassRoster read = ClassRoster.of(files);
        unreadable.forEach(p -> logger.error("class file skipped: {}", p));
        read.problems().forEach(p -> logger.error("class file problem: {}", p));
        roster = read;
        logger.info("classes loaded: {} (selectable: {})", read.ids(),
                read.classes().stream().filter(ClassDefinition::selectable).map(ClassDefinition::id).toList());
    }

    public ClassRoster roster() {
        return roster;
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
        Optional<ClassDefinition> found = roster.get(classId);
        if (found.isEmpty()) return new Result(Outcome.UNKNOWN, classId, List.of());
        ClassDefinition definition = found.get();
        if (!definition.selectable()) return new Result(Outcome.LOCKED, classId, List.of());
        // Build the kit before recording anything, so a broken kit file leaves the player free to try again.
        List<ItemStack> kit = kit(definition, server.registryAccess());
        boolean kitDue = !profiles.get(player).hasFlag(PlayerProfile.STARTER_KIT);
        profiles.update(player, p -> p.withClass(classId).withFlag(PlayerProfile.STARTER_KIT));
        if (!kitDue) kit = List.of();
        logger.info("player {} chose class {} and got {} kit stacks", player, classId, kit.size());
        return new Result(Outcome.CHOSEN, classId, kit);
    }

    /** Forgets a player's pick and the starter kit flag, keeping the rest of their profile. For operators and tests. */
    public boolean reset(MinecraftServer server, UUID player) {
        PlayerProfiles profiles = PlayerProfiles.of(server);
        PlayerProfile before = profiles.get(player);
        if (before.classId().isEmpty() && !before.hasFlag(PlayerProfile.STARTER_KIT)) return false;
        Set<String> flags = new TreeSet<>(before.flags());
        flags.remove(PlayerProfile.STARTER_KIT);
        profiles.update(player, p -> new PlayerProfile(Optional.empty(), flags));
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

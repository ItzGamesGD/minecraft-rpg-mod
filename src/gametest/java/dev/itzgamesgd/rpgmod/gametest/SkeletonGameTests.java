package dev.itzgamesgd.rpgmod.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.RpgModules;
import dev.itzgamesgd.rpgmod.core.RpgContent;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import java.io.Reader;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Phase 0 checks: every feature module starts, and every rpgmod content JSON loads on a real server. */
public final class SkeletonGameTests {
    @GameTest
    public void everyFeatureModuleInitialized(GameTestHelper ctx) {
        List<String> expected = RpgModules.all().stream().map(RpgModule::id).toList();
        ctx.assertTrue(RpgMod.initializedModuleIds().equals(expected),
                "initialized modules " + RpgMod.initializedModuleIds() + " should be " + expected);
        ctx.succeed();
    }

    /**
     * Decision 0004: content is datapack JSON. This walks every reserved content folder as the server sees it
     * (mod jar plus any loaded datapack) and requires each file to be a JSON object. Folders that a feature
     * reads are checked in full by {@link #registeredContentFoldersLoadCleanly}.
     */
    @GameTest
    public void contentJsonLoadsAsObjects(GameTestHelper ctx) {
        ResourceManager resources = ctx.getLevel().getServer().getResourceManager();
        int checked = 0;
        for (String folder : RpgContent.FOLDERS) {
            Map<Identifier, Resource> found = resources.listResources(folder, id -> id.getPath().endsWith(".json"));
            for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
                if (!entry.getKey().getNamespace().equals(RpgIds.MOD_ID)) continue;
                JsonElement parsed;
                try (Reader reader = entry.getValue().openAsReader()) {
                    parsed = JsonParser.parseReader(reader);
                } catch (Exception e) {
                    ctx.assertTrue(false, entry.getKey() + " failed to parse: " + e.getMessage());
                    return;
                }
                ctx.assertTrue(parsed.isJsonObject(), entry.getKey() + " must be a JSON object");
                checked++;
            }
        }
        RpgMod.LOGGER.info("rpgmod content JSON checked: {} files", checked);
        ctx.succeed();
    }

    /**
     * Decision 0018, core 2: every registered content folder loads with no broken file and no broken reference. A new
     * folder is checked here as soon as its feature registers it.
     */
    @GameTest
    public void registeredContentFoldersLoadCleanly(GameTestHelper ctx) {
        ctx.assertTrue(!DataFolders.all().isEmpty(), "at least the classes folder should be registered");
        for (DataFolder<?> folder : DataFolders.all()) {
            ctx.assertTrue(RpgContent.FOLDERS.contains(folder.name()), folder.name() + " should be listed in RpgContent.FOLDERS");
            ctx.assertTrue(folder.problems().isEmpty(), folder.name() + " has problems: " + folder.problems());
            ctx.assertTrue(!folder.all().isEmpty(), folder.name() + " should have at least one entry");
        }
        ctx.succeed();
    }
}

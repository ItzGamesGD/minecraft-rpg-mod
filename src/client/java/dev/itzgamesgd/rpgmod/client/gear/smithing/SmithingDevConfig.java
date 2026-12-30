package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.core.vfx.SmithingUiStylePayload;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Local client dev setting for the active smithing screen proposal.
 * Stored only in {@code config/rpgmod-dev.properties}, never in player profile data.
 */
public final class SmithingDevConfig {
    private static final String FILE_NAME = "rpgmod-dev.properties";
    private static final String KEY = "smithing_proposal";
    private static SmithingProposal active = SmithingProposal.DEFAULT;
    private static boolean loaded;

    private SmithingDevConfig() {
    }

    public static void install() {
        load();
        ClientPlayNetworking.registerGlobalReceiver(SmithingUiStylePayload.TYPE, (payload, context) -> {
            set(SmithingProposal.parse(payload.proposal()));
            Minecraft client = context.client();
            if (client.gui.screen() instanceof SmithingScreen screen) {
                screen.refreshProposal();
            }
        });
    }

    public static SmithingProposal current() {
        if (!loaded) load();
        return active;
    }

    public static void set(SmithingProposal proposal) {
        active = proposal == null ? SmithingProposal.DEFAULT : proposal;
        loaded = true;
        save();
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    private static void load() {
        loaded = true;
        Path file = path();
        if (!Files.isRegularFile(file)) {
            active = SmithingProposal.DEFAULT;
            return;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
            active = SmithingProposal.parse(props.getProperty(KEY, "default"));
        } catch (IOException e) {
            RpgMod.LOGGER.warn("Could not read dev smithing config {}", file, e);
            active = SmithingProposal.DEFAULT;
        }
    }

    private static void save() {
        Path file = path();
        Properties props = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException ignored) {
            }
        }
        props.setProperty(KEY, active.id());
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                props.store(out, "rpgmod client dev settings (not player data)");
            }
        } catch (IOException e) {
            RpgMod.LOGGER.warn("Could not write dev smithing config {}", file, e);
        }
    }
}

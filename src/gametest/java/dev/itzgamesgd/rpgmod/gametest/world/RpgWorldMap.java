package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.BorderStyle;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import dev.itzgamesgd.rpgmod.zone.world.RegionPalette;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;

/**
 * Draws the RPG world from above, from the real biome source and vanilla's climate noise: one pixel per
 * {@code blocksPerPixel} blocks, each region in its own color, lighter or darker by which of its biomes is there,
 * blue for sea, pale blue for river borders, gray for ridge borders, white rings for reserved places. Also prints an
 * ASCII version to the log, and the PNG as base64 lines so it can be read back from a CI log.
 */
final class RpgWorldMap {
    private static final Map<String, Integer> REGION_COLORS = Map.of(
            "forest", 0x3E8E3E,
            "plains", 0xB7C95A,
            "volcano", 0xB5482E,
            "winter", 0xD8E6EE,
            "desert", 0xE3C77A);
    private static final String LETTERS = "FPVWD";

    private RpgWorldMap() {
    }

    static BufferedImage render(RegionBiomeSource source, BiomeResolver resolver, int blocksPerPixel, double extent) {
        RegionLayout layout = source.layout();
        int half = (int) Math.ceil(layout.radius() * extent / blocksPerPixel);
        int size = half * 2 + 1;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int px = 0; px < size; px++) {
            for (int pz = 0; pz < size; pz++) {
                int x = (px - half) * blocksPerPixel;
                int z = (pz - half) * blocksPerPixel;
                image.setRGB(px, pz, color(source, resolver, layout, x, z));
            }
        }
        for (PlaceSlot slot : layout.places()) {
            RegionLayout.Point c = layout.centerOf(slot);
            double r = Math.max(1.5, slot.radius() / (double) blocksPerPixel);
            for (int a = 0; a < 64; a++) {
                double t = a * Math.PI * 2 / 64;
                int px = (int) Math.round(c.x() / blocksPerPixel + half + Math.cos(t) * r);
                int pz = (int) Math.round(c.z() / blocksPerPixel + half + Math.sin(t) * r);
                if (px >= 0 && pz >= 0 && px < size && pz < size) image.setRGB(px, pz, 0xFFFFFF);
            }
        }
        return image;
    }

    private static int color(RegionBiomeSource source, BiomeResolver resolver, RegionLayout layout, int x, int z) {
        RegionHit hit = layout.at(x + 0.5, z + 0.5);
        Holder<Biome> biome = resolver.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z));
        if (hit.onBorder()) return hit.style().kind() == BorderStyle.Kind.RIVER ? 0x7FC8FF : 0x6E6E6E;
        if (!hit.inside()) return shade(0x4A4A4A, biome.hashCode() % 5 / 20.0);
        RegionPalette palette = source.palettes().get(hit.region());
        if (palette.ocean().equals(biome)) return 0x2B5FA8;
        int index = 0;
        List<Holder<Biome>> land = palette.land().stream().toList();
        for (int i = 0; i < land.size(); i++) if (land.get(i).equals(biome)) index = i;
        return shade(REGION_COLORS.getOrDefault(hit.region(), 0xFF00FF), (index - (land.size() - 1) / 2.0) * 0.12);
    }

    private static int shade(int rgb, double amount) {
        int r = clamp((int) (((rgb >> 16) & 255) * (1 + amount)));
        int g = clamp((int) (((rgb >> 8) & 255) * (1 + amount)));
        int b = clamp((int) ((rgb & 255) * (1 + amount)));
        return r << 16 | g << 8 | b;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static String ascii(RegionLayout layout, int columns) {
        StringBuilder out = new StringBuilder();
        double extent = layout.radius() * 1.1;
        int rows = columns / 2;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < columns; col++) {
                double x = (col + 0.5) / columns * 2 * extent - extent;
                double z = (row + 0.5) / rows * 2 * extent - extent;
                RegionHit hit = layout.at(x, z);
                char ch;
                if (hit.onBorder()) ch = hit.style().kind() == BorderStyle.Kind.RIVER ? '~' : '^';
                else if (!hit.inside()) ch = '.';
                else ch = LETTERS.charAt(Math.max(0, layout.regionIds().indexOf(hit.region())) % LETTERS.length());
                out.append(ch);
            }
            out.append('\n');
        }
        return out.toString();
    }

    static Path write(BufferedImage image, Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        ImageIO.write(image, "png", file.toFile());
        return file.toAbsolutePath();
    }

    /** Prints the image as base64 lines {@code <marker> <name> <n>/<total> <chunk>} so a CI log carries it. */
    static void printBase64(String marker, String name, BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, format, bytes);
        String b64 = Base64.getEncoder().encodeToString(bytes.toByteArray());
        int chunk = 3000;
        int total = (b64.length() + chunk - 1) / chunk;
        for (int i = 0; i < total; i++) {
            System.out.println(marker + " " + name + " " + (i + 1) + "/" + total + " "
                    + b64.substring(i * chunk, Math.min(b64.length(), (i + 1) * chunk)));
        }
    }
}

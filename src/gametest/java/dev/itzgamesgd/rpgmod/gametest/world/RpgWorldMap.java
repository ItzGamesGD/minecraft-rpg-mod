package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.layout.BorderStyle;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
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
 * Draws the RPG world from above. The biome map comes from the real biome source and its climate noise: one pixel per
 * {@code blocksPerPixel} blocks, each region in its own color, lighter or darker by which of its biomes is there,
 * dark for landmarks with a biome of their own, pale blue for river borders, gray for ridge borders, white rings for
 * places, purple ones for the ground levelled around them and black rings for landmarks. The height map ({@link #renderHeights}) shows the ground. Also prints
 * an ASCII version to the log, and the PNG as base64 lines so it can be read back from a CI log.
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
        drawSlots(image, layout, blocksPerPixel, half);
        return image;
    }

    /** White rings for places, purple ones around the ground kept for levelling them, black rings for landmarks. */
    private static void drawSlots(BufferedImage image, RegionLayout layout, int blocksPerPixel, int half) {
        layout.slots().forEach(slot -> {
            RegionLayout.Point c = layout.centerOf(slot);
            if (slot.range() > slot.radius()) drawRing(image, c, slot.range(), blocksPerPixel, half, 0xD02090);
            drawRing(image, c, slot.radius(), blocksPerPixel, half, slot instanceof Landmark ? 0x000000 : 0xFFFFFF);
        });
    }

    private static void drawRing(BufferedImage image, RegionLayout.Point c, double radius, int blocksPerPixel, int half, int rgb) {
        double r = Math.max(1.5, radius / blocksPerPixel);
        int steps = (int) Math.max(64, r * 8);
        for (int a = 0; a < steps; a++) {
            double t = a * Math.PI * 2 / steps;
            int px = (int) Math.round(c.x() / blocksPerPixel + half + Math.cos(t) * r);
            int pz = (int) Math.round(c.z() / blocksPerPixel + half + Math.sin(t) * r);
            if (px < 0 || pz < 0 || px >= image.getWidth() || pz >= image.getHeight()) continue;
            image.setRGB(px, pz, rgb);
        }
    }

    interface HeightAt {
        float at(int blockX, int blockZ);
    }

    /**
     * The ground height from above: blue below sea level (63), then green, brown, gray and white upward to y 240, with
     * light from the north-west so slopes show. Border lines are drawn dark. Takes the height the terrain files ask
     * for, so the ridge and river blocks that borders add later are not in it.
     */
    static BufferedImage renderHeights(RegionLayout layout, HeightAt height, int blocksPerPixel, double extent) {
        int half = (int) Math.ceil(layout.radius() * extent / blocksPerPixel);
        int size = half * 2 + 1;
        float[][] y = new float[size + 1][size + 1];
        for (int px = 0; px <= size; px++) {
            for (int pz = 0; pz <= size; pz++) y[px][pz] = height.at((px - half) * blocksPerPixel, (pz - half) * blocksPerPixel);
        }
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int px = 0; px < size; px++) {
            for (int pz = 0; pz < size; pz++) {
                float h = y[px][pz];
                double slope = ((y[px + 1][pz] - h) + (y[px][pz + 1] - h)) / blocksPerPixel;
                int rgb = shade(heightColor(h), Math.max(-0.6, Math.min(0.6, slope * 0.5)));
                RegionHit hit = layout.at((px - half) * blocksPerPixel, (pz - half) * blocksPerPixel);
                image.setRGB(px, pz, hit.borderDistance() < blocksPerPixel * 0.75 ? 0x303030 : rgb);
            }
        }
        drawSlots(image, layout, blocksPerPixel, half);
        return image;
    }

    private static int heightColor(float y) {
        float[] at = {30, 62.9F, 63, 80, 110, 150, 190, 240};
        int[] colors = {0x123A78, 0x4E93D8, 0x7FB060, 0xA8C070, 0xC2A868, 0x94745A, 0xA0A0A0, 0xFFFFFF};
        if (y <= at[0]) return colors[0];
        for (int i = 1; i < at.length; i++) {
            if (y > at[i]) continue;
            float t = (y - at[i - 1]) / (at[i] - at[i - 1]);
            int out = 0;
            for (int s = 16; s >= 0; s -= 8) {
                int a = (colors[i - 1] >> s) & 255;
                int b = (colors[i] >> s) & 255;
                out |= Math.round(a + (b - a) * t) << s;
            }
            return out;
        }
        return colors[colors.length - 1];
    }

    private static int color(RegionBiomeSource source, BiomeResolver resolver, RegionLayout layout, int x, int z) {
        RegionHit hit = layout.at(x + 0.5, z + 0.5);
        Holder<Biome> biome = resolver.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z));
        if (hit.onBorder()) return hit.style().kind() == BorderStyle.Kind.RIVER ? 0x7FC8FF : 0x6E6E6E;
        if (!hit.inside()) return shade(0x4A4A4A, biome.hashCode() % 5 / 20.0);
        RegionPalette palette = source.palettes().get(hit.region());
        if (source.landmarkBiomes().containsValue(biome)) return shade(REGION_COLORS.getOrDefault(hit.region(), 0xFF00FF), -0.35);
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

package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.combat.fight.GroundField;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Cold that stays on the ground for a while (decision 0103): a sheet of ice, or mist. */
final class Colds {
    private static final String SHEETS = "sheet_ice";
    private static final int GLOW = 0x3C78C8;
    /** So many different sheets, and so many moments of each. */
    private static final int KINDS = 4;
    private static final int GLIMMER = 3;
    /** How many sheets lie on a square block, how many puffs hang over one, and how many of each at most. */
    private static final double SHEETED = 0.95;
    private static final double MISTED = 1.1;
    private static final int MOST = 90;
    /** In ticks: until it has run to its edge, and how long it takes to go. */
    private static final float RUNS = 5;
    private static final float GOES = 12;

    /** One sheet, puff or spike. {@code when} is how much later than the middle it comes, from 0 to 1. */
    private record Piece(Vec3 at, float when, double size, int which, Floor floor, Ices.Spike spike) {
    }

    private record Field(GroundField what, float since, List<Piece> pieces) {
        boolean mist() {
            return what.look().equals(GroundField.MIST);
        }

        /** How much of a piece is there now, from 0 to 1. */
        double there(Piece piece, float now) {
            float age = now - since;
            return Mth.clamp((age - piece.when * RUNS) / 4, 0, 1) * Mth.clamp((what.ticks() - age - (1 - piece.when) * 4) / GOES, 0, 1);
        }
    }

    private static final List<Field> FIELDS = new ArrayList<>();

    private Colds() {
    }

    static void clear() {
        FIELDS.clear();
    }

    static void tick() {
        FIELDS.removeIf(one -> FightEffects.now() - one.since > one.what.ticks());
    }

    static void add(ClientLevel level, GroundField what) {
        Random random = new Random(Double.hashCode(what.at().x * 31 + what.at().z));
        boolean mist = what.look().equals(GroundField.MIST);
        double half = Math.toRadians(what.angle() / 2);
        int many = (int) Math.min(MOST, (mist ? MISTED : SHEETED) * half * what.reach() * what.reach());
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            double far = Math.sqrt((i + random.nextDouble()) / many) * what.reach();
            double angle = Math.toRadians(what.yaw()) + (2 * random.nextDouble() - 1) * half;
            double x = what.at().x - Math.sin(angle) * far;
            double z = what.at().z + Math.cos(angle) * far;
            double y = GroundMarks.ground(level, x, what.at().y, z);
            if (Double.isNaN(y)) continue;
            Vec3 at = new Vec3(x, y, z);
            float when = (float) (far / what.reach());
            double size = 0.75 + 0.45 * random.nextDouble();
            Ices.Spike spike = mist || random.nextInt(4) > 0 ? null : new Ices.Spike(new Vec3(0, -0.05, 0),
                    new Vec3(random.nextDouble() - 0.5, 1, random.nextDouble() - 0.5).normalize().scale(0.22 + 0.3 * random.nextDouble()), 0.07 + 0.03 * random.nextDouble(), i);
            pieces.add(new Piece(at, when, size, random.nextInt(24), mist ? null : new Floor(level, at, size, random.nextInt(8)), spike));
        }
        FIELDS.add(new Field(what, FightEffects.now(), pieces));
    }

    static void draw(LevelRenderContext context, Vec3 camera, float yaw, float now) {
        if (FIELDS.isEmpty()) return;
        List<Field> sheets = FIELDS.stream().filter(one -> !one.mist()).toList();
        List<Field> mists = FIELDS.stream().filter(Field::mist).toList();
        if (!sheets.isEmpty()) {
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FightEffects.LIGHT, (pose, buffer) -> each(sheets, now, (piece, i, there) ->
                    piece.floor.shine(new Brush(pose, buffer, piece.at.subtract(camera)), GLOW, 0.3 * there)));
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(SHEETS), (pose, buffer) -> each(sheets, now, (piece, i, there) ->
                    piece.floor.lay(new Brush(pose, buffer, piece.at.subtract(camera)).clear(there), SHEETS, Math.floorMod(piece.which, KINDS) * GLIMMER + Math.floorMod((int) (now / 7) + piece.which, GLIMMER), 0.0004 * i)));
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.solid(), (pose, buffer) -> each(sheets, now, (piece, i, there) -> {
                if (piece.spike != null) new Ices.Spike(piece.spike.foot(), piece.spike.way().scale(there), piece.spike.half(), piece.which).draw(new Brush(pose, buffer, piece.at.subtract(camera)));
            }));
        }
        if (mists.isEmpty()) return;
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FightEffects.LIGHT, (pose, buffer) -> mists.forEach(one -> {
            // The ground is pale under it.
            double seen = Mth.clamp((now - one.since) / 8, 0, 1) * Mth.clamp((one.what.ticks() - now + one.since) / GOES, 0, 1);
            Brush brush = new Brush(pose, buffer, one.what.at().subtract(camera));
            for (int i = 0; i < 24; i++) {
                double a = i * Mth.TWO_PI / 24;
                double b = (i + 1) * Mth.TWO_PI / 24;
                double far = one.what.reach();
                brush.to(0, 0.04, 0, 0.16 * seen).to(0, 0.04, 0, 0.16 * seen).to(Math.cos(a) * far, 0.04, Math.sin(a) * far, 0).to(Math.cos(b) * far, 0.04, Math.sin(b) * far, 0).fill(GLOW);
            }
        }));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(Ices.MIST), (pose, buffer) -> each(mists, now, (piece, i, there) -> {
            // Every puff drifts around the middle, swells, thins out and comes again somewhere near.
            double age = Mth.positiveModulo(now / 60 + piece.which / 24.0, 1);
            double drift = (age - 0.5) * 1.8;
            double angle = piece.which * 0.26;
            double x = Math.cos(angle) * drift;
            double z = Math.sin(angle) * drift;
            double high = 0.18 + 0.75 * (piece.which % 5) / 4.0;
            Vec3 at = piece.at.add(x, high, z).subtract(camera);
            // Not right before the eyes.
            double near = Mth.clamp((at.length() - 1) / 1.8, 0, 1);
            Ices.puff(new Brush(pose, buffer, at), 0, 0, 0, yaw, piece.which, 1.7 * piece.size * (0.8 + 0.5 * age), 0.95 * there * near * Math.pow(Math.sin(Math.PI * age), 0.7));
        }));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(Ices.FLAKES), (pose, buffer) -> each(mists, now, (piece, i, there) -> {
            double age = Mth.positiveModulo(now / 44 + piece.which / 24.0 + i * 0.13, 1);
            Vec3 at = piece.at.add(0.6 * Math.sin(5 * age + i), 1.9 * (1 - age), 0.6 * Math.cos(4 * age + i)).subtract(camera);
            Ices.flake(new Brush(pose, buffer, at), 0, 0, 0, yaw, piece.which, 0.13, there * Math.min(1, 5 * Math.min(age, 1 - age)));
        }));
    }

    private interface Laid {
        void draw(Piece piece, int which, double there);
    }

    private static void each(List<Field> fields, float now, Laid laid) {
        for (Field one : fields) {
            for (int i = 0; i < one.pieces.size(); i++) {
                double there = one.there(one.pieces.get(i), now);
                if (there > 0.03) laid.draw(one.pieces.get(i), i, there);
            }
        }
    }
}

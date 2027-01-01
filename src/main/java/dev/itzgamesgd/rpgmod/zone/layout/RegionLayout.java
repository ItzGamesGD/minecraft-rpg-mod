package dev.itzgamesgd.rpgmod.zone.layout;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The region layout of an RPG world (decision 0012, 0013): one center region inside a circle and the other regions
 * in equal sectors around it, all inside a map of the given radius. Only the radius has to be chosen; by default the
 * center circle is sized so every region gets the same area. Borders are the center circle, the lines between ring
 * regions and the map edge. Plain Java, so the geometry is unit tested without Minecraft.
 *
 * <p>Directions: angle 0 is north (-Z) and angles grow clockwise, so 90 is east (+X). Ring regions are listed
 * clockwise starting at {@code start_angle}.
 */
public final class RegionLayout {
    /** One region's data that is not geometry. Empty for now; region levels live in {@code data/rpgmod/region_levels}. */
    public record RegionSpec(String id) {
    }

    /** A point in block coordinates. */
    public record Point(double x, double z) {
        public int blockX() {
            return (int) Math.floor(x);
        }

        public int blockZ() {
            return (int) Math.floor(z);
        }
    }

    private final int radius;
    private final String centerRegion;
    private final double centerRadius;
    private final List<String> ring;
    private final double startAngle;
    private final BorderStyle centerBorder;
    private final BorderStyle ringBorder;
    private final BorderStyle edgeBorder;
    private final Map<String, RegionSpec> regions;
    private final List<PlaceSlot> places;
    private final List<Landmark> landmarks;
    /** Farther from a trail than this nobody asks; wider than any scattered structure. */
    private static final double TRAIL_VIEW = 64.0;

    private Point start = new Point(0.0, 0.0);
    private float startYaw = 180.0F;
    private List<Trail> trails = List.of();
    /** Made when somebody asks for it. */
    private volatile Roads roads;
    /** Blocks to either side of a trail in which nothing is built by chance, by the trail's id (decision 0079). */
    private Map<String, Double> quiet = Map.of();
    private JsonObject source = new JsonObject();

    RegionLayout(int radius, String centerRegion, Double centerFraction, List<String> ring, double startAngle,
                 BorderStyle centerBorder, BorderStyle ringBorder, BorderStyle edgeBorder,
                 Map<String, RegionSpec> regions, List<PlaceSlot> places, List<Landmark> landmarks) {
        if (radius < 512) throw new IllegalArgumentException("radius must be at least 512 blocks");
        if (ring.size() < 2) throw new IllegalArgumentException("ring needs at least 2 regions");
        Set<String> ids = new LinkedHashSet<>();
        ids.add(centerRegion);
        for (String id : ring) {
            if (!ids.add(id)) throw new IllegalArgumentException("region " + id + " is listed twice");
        }
        if (!regions.keySet().equals(ids)) {
            throw new IllegalArgumentException("regions " + regions.keySet() + " must be exactly the center and ring " + ids);
        }
        double fraction = centerFraction != null ? centerFraction : Math.sqrt(1.0 / (ring.size() + 1));
        if (fraction <= 0.05 || fraction >= 0.9) throw new IllegalArgumentException("center radius_fraction must be in (0.05, 0.9)");
        this.radius = radius;
        this.centerRegion = centerRegion;
        this.centerRadius = radius * fraction;
        this.ring = List.copyOf(ring);
        this.startAngle = normalize(startAngle);
        this.centerBorder = centerBorder;
        this.ringBorder = ringBorder;
        this.edgeBorder = edgeBorder;
        this.regions = Collections.unmodifiableMap(new LinkedHashMap<>(regions));
        this.places = List.copyOf(places);
        this.landmarks = List.copyOf(landmarks);
        validateSlots();
    }

    public int radius() {
        return radius;
    }

    public double centerRadius() {
        return centerRadius;
    }

    public String centerRegion() {
        return centerRegion;
    }

    public List<String> ring() {
        return ring;
    }

    public double startAngle() {
        return startAngle;
    }

    public double sectorAngle() {
        return 360.0 / ring.size();
    }

    /** Every region id: the center first, then the ring clockwise. */
    public List<String> regionIds() {
        List<String> ids = new ArrayList<>();
        ids.add(centerRegion);
        ids.addAll(ring);
        return ids;
    }

    public Optional<RegionSpec> region(String id) {
        return Optional.ofNullable(regions.get(id));
    }

    public List<PlaceSlot> places() {
        return places;
    }

    /** The big terrain shapes at fixed spots (decision 0014). */
    public List<Landmark> landmarks() {
        return landmarks;
    }

    /** Every place and landmark. Their ids share one namespace. */
    public Stream<Slot> slots() {
        return Stream.concat(places.stream(), landmarks.stream());
    }

    public RegionGeometry geometry() {
        return new RegionGeometry(radius, centerRadius, startAngle, centerRegion, ring);
    }

    /** Where a new world puts its players: the middle of the map, or a spot next to the middle of a place. */
    public Point start() {
        return start;
    }

    /** Which way they look at first, as a yaw in degrees. */
    public float startYaw() {
        return startYaw;
    }

    /** The roads over the land (decision 0032). */
    public List<Trail> trails() {
        return trails;
    }

    /** The same as one net. */
    public Roads roads() {
        if (roads == null) roads = new Roads(trails);
        return roads;
    }

    /** The JSON this layout was read from, so it can be written back unchanged. */
    public JsonObject toJson() {
        return source.deepCopy();
    }

    public BorderStyle style(Border border) {
        return switch (border) {
            case CENTER -> centerBorder;
            case RING -> ringBorder;
            case EDGE -> edgeBorder;
        };
    }

    /** The ring region across the map from {@code id}, or empty for the center region or an odd-sized ring. */
    public Optional<String> opposite(String id) {
        int i = ring.indexOf(id);
        if (i < 0 || ring.size() % 2 != 0) return Optional.empty();
        return Optional.of(ring.get((i + ring.size() / 2) % ring.size()));
    }

    /** Which region a column is in, and how far it is from the nearest border line. */
    public RegionHit at(double x, double z) {
        double r = Math.hypot(x, z);
        if (r > radius) return new RegionHit(null, Border.EDGE, r - radius, edgeBorder);
        if (r < centerRadius) return new RegionHit(centerRegion, Border.CENTER, centerRadius - r, centerBorder);
        double sector = sectorAngle();
        double rel = normalize(angleOf(x, z) - startAngle);
        int index = Math.min((int) (rel / sector), ring.size() - 1);
        double intoSector = rel - index * sector;
        double toLine = Math.min(intoSector, sector - intoSector);
        double lineDistance = toLine >= 90.0 ? r : r * Math.sin(Math.toRadians(toLine));
        double toCenter = r - centerRadius;
        double toEdge = radius - r;
        String region = ring.get(index);
        if (lineDistance <= toCenter && lineDistance <= toEdge) return new RegionHit(region, Border.RING, lineDistance, ringBorder);
        if (toCenter <= toEdge) return new RegionHit(region, Border.CENTER, toCenter, centerBorder);
        return new RegionHit(region, Border.EDGE, toEdge, edgeBorder);
    }

    /** A point well inside the region: the map center for the center region, the middle of the sector otherwise. */
    public Point middleOf(String id) {
        if (id.equals(centerRegion)) return new Point(0.0, 0.0);
        return relative(id, 0.5, 0.5);
    }

    /** The center of a reserved place or landmark. */
    public Point centerOf(Slot slot) {
        return relative(slot.region(), slot.along(), slot.depth());
    }

    /** Clockwise quarter turns, 0 to 3, of the structure on a place. */
    public int quarterTurns(PlaceSlot slot) {
        return slot.facing().quarterTurns(centerOf(slot));
    }

    /** A point given relative to a region, as {@link Slot} describes. */
    public Point relative(String id, double along, double depth) {
        if (id.equals(centerRegion)) return polar(along * 360.0, depth * centerRadius);
        int index = ring.indexOf(id);
        if (index < 0) throw new IllegalArgumentException("unknown region " + id);
        double angle = startAngle + (index + along) * sectorAngle();
        return polar(angle, centerRadius + depth * (radius - centerRadius));
    }

    /** The place slot whose footprint covers the column, if any. */
    public Optional<PlaceSlot> placeAt(double x, double z) {
        for (PlaceSlot slot : places) {
            Point c = centerOf(slot);
            if (Math.hypot(x - c.x(), z - c.z()) <= slot.radius()) return Optional.of(slot);
        }
        return Optional.empty();
    }

    /** The landmark whose footprint covers the column, if any. */
    public Optional<Landmark> landmarkAt(double x, double z) {
        for (Landmark landmark : landmarks) {
            Point c = centerOf(landmark);
            if (Math.hypot(x - c.x(), z - c.z()) <= landmark.radius()) return Optional.of(landmark);
        }
        return Optional.empty();
    }

    /** Blocks from a point inside the map to the nearest drawn border, place with its levelled ground, landmark or trail. Negative on one of them. */
    public double clearAt(double x, double z) {
        double clear = clearOfBorders(new Point(x, z));
        for (Slot slot : (Iterable<Slot>) slots()::iterator) {
            Point c = centerOf(slot);
            clear = Math.min(clear, Math.hypot(x - c.x(), z - c.z()) - slot.range());
        }
        for (Trail trail : trails) {
            Trail.Spot spot = trail.nearest(x, z, TRAIL_VIEW);
            if (spot != null) clear = Math.min(clear, spot.distance() - trail.width() / 2);
        }
        return clear;
    }

    /** Whether something that reaches that far around there would be seen from a trail that is to have nothing beside it. */
    public boolean quietAt(double x, double z, double reach) {
        for (Trail trail : trails) {
            double within = quiet(trail);
            if (within > 0 && trail.nearest(x, z, within + reach) != null) return true;
        }
        return false;
    }

    /** 0 for a trail that may have anything beside it. */
    public double quiet(Trail trail) {
        return quiet.getOrDefault(trail.id(), 0.0);
    }

    /** The point on the border line between two neighbouring ring regions, at the given distance from the center. */
    public Point ringLine(int index, double distance) {
        return polar(startAngle + index * sectorAngle(), distance);
    }

    public static Point polar(double angleDegrees, double distance) {
        double a = Math.toRadians(angleDegrees);
        return new Point(Math.sin(a) * distance, -Math.cos(a) * distance);
    }

    /** Angle of a column seen from the map center, 0 north, clockwise, in [0, 360). */
    public static double angleOf(double x, double z) {
        return normalize(Math.toDegrees(Math.atan2(x, -z)));
    }

    static double normalize(double degrees) {
        double d = degrees % 360.0;
        return d < 0 ? d + 360.0 : d;
    }

    private void validateSlots() {
        List<Slot> slots = slots().toList();
        Set<String> seen = new LinkedHashSet<>();
        for (Slot slot : slots) {
            String name = name(slot);
            if (!seen.add(slot.id())) throw new IllegalArgumentException(name + " is listed twice");
            if (!regions.containsKey(slot.region())) {
                throw new IllegalArgumentException(name + " is in unknown region " + slot.region());
            }
            Point c = centerOf(slot);
            RegionHit hit = at(c.x(), c.z());
            if (!slot.region().equals(hit.region())) {
                throw new IllegalArgumentException(name + " center falls in " + hit.region() + ", not " + slot.region());
            }
            for (Border border : Border.values()) {
                double clear = clearOf(border, c);
                if (clear > slot.range()) continue;
                throw new IllegalArgumentException(name + " (" + extent(slot, clear <= slot.radius()) + ") touches a border ("
                        + border.name().toLowerCase(Locale.ROOT) + "): only " + Math.round(clear) + " blocks clear");
            }
        }
        for (int i = 0; i < slots.size(); i++) {
            for (int j = i + 1; j < slots.size(); j++) {
                Slot a = slots.get(i);
                Slot b = slots.get(j);
                Point pa = centerOf(a);
                Point pb = centerOf(b);
                double apart = Math.hypot(pa.x() - pb.x(), pa.z() - pb.z());
                if (apart >= a.range() + b.range()) continue;
                boolean themselves = apart < a.radius() + b.radius();
                throw new IllegalArgumentException(name(a) + " (" + extent(a, themselves) + ") and " + name(b) + " ("
                        + extent(b, themselves) + ") overlap: only " + Math.round(apart) + " blocks apart");
            }
        }
    }

    private static String extent(Slot slot, boolean itself) {
        return itself || slot.range() == slot.radius() ? "radius " + slot.radius() : "levelled out to " + Math.round(slot.range());
    }

    /** Blocks from a point inside the map to the nearest drawn border, whichever kind it is. */
    private double clearOfBorders(Point p) {
        double clear = Double.POSITIVE_INFINITY;
        for (Border border : Border.values()) clear = Math.min(clear, clearOf(border, p));
        return clear;
    }

    /** Blocks from a point inside the map to where one kind of border is drawn. The center region only meets its own. */
    private double clearOf(Border border, Point p) {
        if (border != Border.CENTER && Math.hypot(p.x(), p.z()) < centerRadius) return Double.POSITIVE_INFINITY;
        BorderStyle style = style(border);
        int drawn = style.kind() == BorderStyle.Kind.NONE ? 0 : style.halfWidth();
        return geometry().borderDistance(border, p.x(), p.z()) - drawn;
    }

    private static String name(Slot slot) {
        return (slot instanceof Landmark ? "landmark " : "place ") + slot.id();
    }

    // ---- JSON ----

    /** Reads a layout file (the {@code layout} object of {@code data/rpgmod/worldgen/world_preset/rpg.json}). Throws with a readable message. */
    public static RegionLayout parse(JsonObject json) {
        int radius = integer(json, "radius");
        JsonObject center = object(json, "center");
        String centerRegion = string(center, "region");
        Double fraction = center.has("radius_fraction") ? center.get("radius_fraction").getAsDouble() : null;
        JsonObject ringJson = object(json, "ring");
        double start = ringJson.has("start_angle") ? ringJson.get("start_angle").getAsDouble() : 0.0;
        List<String> ring = new ArrayList<>();
        for (JsonElement e : array(ringJson, "regions")) ring.add(e.getAsString());
        JsonObject borders = object(json, "borders");
        BorderStyle centerBorder = border(object(borders, "center"));
        BorderStyle ringBorder = border(object(borders, "ring"));
        BorderStyle edgeBorder = border(object(borders, "edge"));
        Map<String, RegionSpec> regions = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : object(json, "regions").entrySet()) {
            if (!e.getValue().isJsonObject()) throw new IllegalArgumentException("region " + e.getKey() + " must be an object");
            regions.put(e.getKey(), new RegionSpec(e.getKey()));
        }
        List<PlaceSlot> places = new ArrayList<>();
        if (json.has("places")) {
            for (JsonElement e : array(json, "places")) {
                JsonObject p = e.getAsJsonObject();
                String kind = string(p, "kind");
                places.add(new PlaceSlot(string(p, "id"), string(p, "region"), kind,
                        number(p, "along"), number(p, "depth"), integer(p, "radius"), reach(p, kind, json),
                        p.has("facing") ? Facing.parse(string(p, "id"), string(p, "facing")) : Facing.NORTH,
                        p.has("level") ? Optional.of(p.get("level").getAsBoolean()) : Optional.empty()));
            }
        }
        List<Landmark> landmarks = new ArrayList<>();
        if (json.has("landmarks")) {
            for (JsonElement e : array(json, "landmarks")) {
                JsonObject l = e.getAsJsonObject();
                Landmark.Lake lake = null;
                if (l.has("lake")) {
                    JsonObject k = object(l, "lake");
                    lake = new Landmark.Lake(string(k, "block"), integer(k, "radius"), integer(k, "level"));
                }
                landmarks.add(new Landmark(string(l, "id"), string(l, "region"), number(l, "along"), number(l, "depth"),
                        integer(l, "radius"), lake, flows(l), vents(l)));
            }
        }
        RegionLayout layout = new RegionLayout(radius, centerRegion, fraction, ring, start, centerBorder, ringBorder,
                edgeBorder, regions, places, landmarks);
        if (json.has("start")) {
            JsonObject s = object(json, "start");
            String place = string(s, "place");
            PlaceSlot slot = places.stream().filter(p -> p.id().equals(place)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("start names unknown place " + place));
            Point c = layout.centerOf(slot);
            layout.start = new Point(c.x() + number(s, "x"), c.z() + number(s, "z"));
            if (s.has("yaw")) layout.startYaw = (float) number(s, "yaw");
        }
        if (json.has("trails")) {
            List<Trail> trails = new ArrayList<>();
            Map<String, Double> quiet = new HashMap<>();
            for (JsonElement e : array(json, "trails")) {
                JsonObject t = e.getAsJsonObject();
                List<Point> spots = new ArrayList<>();
                for (JsonElement spot : array(t, "through")) spots.add(layout.beside(string(t, "id"), spot.getAsJsonObject()));
                List<Trail.Sign> signs = new ArrayList<>();
                if (t.has("signs")) {
                    for (JsonElement sign : array(t, "signs")) {
                        signs.add(new Trail.Sign((int) number(sign.getAsJsonObject(), "at"), string(sign.getAsJsonObject(), "text")));
                    }
                }
                List<Integer> fights = new ArrayList<>();
                if (t.has("fights")) for (JsonElement fight : array(t, "fights")) fights.add(fight.getAsInt());
                trails.add(Trail.through(string(t, "id"), number(t, "width"), spots, signs, fights));
                if (t.has("quiet")) quiet.put(string(t, "id"), number(t, "quiet"));
            }
            layout.trails = List.copyOf(trails);
            layout.quiet = Map.copyOf(quiet);
        }
        layout.source = json.deepCopy();
        return layout;
    }

    /** A spot given as a place and the blocks from its middle. */
    private Point beside(String trail, JsonObject spot) {
        String place = string(spot, "place");
        Point c = places.stream().filter(p -> p.id().equals(place)).findFirst().map(this::centerOf)
                .orElseThrow(() -> new IllegalArgumentException("trail " + trail + " goes to unknown place " + place));
        return new Point(c.x() + number(spot, "x"), c.z() + number(spot, "z"));
    }

    /** A place's own {@code reach}, or that of its kind. Worlds made before decision 0016 have neither in their layout. */
    private static double reach(JsonObject place, String kind, JsonObject layout) {
        if (place.has("reach")) return number(place, "reach");
        if (!layout.has("place_kinds")) return 1.0;
        JsonObject kinds = object(layout, "place_kinds");
        if (!kinds.has(kind)) throw new IllegalArgumentException("place " + string(place, "id") + " has no reach, and neither has its kind " + kind);
        return number(object(kinds, kind), "reach");
    }

    private static List<LavaFlow> flows(JsonObject landmark) {
        List<LavaFlow> flows = new ArrayList<>();
        if (!landmark.has("flows")) return flows;
        for (JsonElement e : array(landmark, "flows")) {
            JsonObject f = e.getAsJsonObject();
            flows.add(new LavaFlow(string(f, "id"), string(f, "block"), number(f, "angle"), number(f, "from"), number(f, "to"),
                    number(f, "width"), number(f, "bend")));
        }
        return flows;
    }

    private static List<Landmark.Vent> vents(JsonObject landmark) {
        List<Landmark.Vent> vents = new ArrayList<>();
        if (!landmark.has("vents")) return vents;
        for (JsonElement e : array(landmark, "vents")) {
            vents.add(new Landmark.Vent(number(e.getAsJsonObject(), "angle"), number(e.getAsJsonObject(), "at")));
        }
        return vents;
    }

    private static BorderStyle border(JsonObject json) {
        BorderStyle.Kind kind = BorderStyle.Kind.parse(string(json, "kind"));
        int halfWidth = json.has("half_width") ? json.get("half_width").getAsInt() : 0;
        int size = json.has("size") ? json.get("size").getAsInt() : 0;
        return new BorderStyle(kind, halfWidth, size);
    }

    private static JsonObject object(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonObject()) throw new IllegalArgumentException("'" + key + "' must be an object");
        return json.getAsJsonObject(key);
    }

    private static JsonArray array(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonArray()) throw new IllegalArgumentException("'" + key + "' must be a list");
        return json.getAsJsonArray(key);
    }

    private static String string(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) throw new IllegalArgumentException("'" + key + "' is missing");
        return json.get(key).getAsString();
    }

    private static double number(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) throw new IllegalArgumentException("'" + key + "' is missing");
        return json.get(key).getAsDouble();
    }

    private static int integer(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) throw new IllegalArgumentException("'" + key + "' is missing");
        return json.get(key).getAsInt();
    }
}

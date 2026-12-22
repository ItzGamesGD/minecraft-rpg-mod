package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * What the layout says about one column. {@code region} is null outside the map. {@code borderDistance} is the
 * distance in blocks to the nearest border line ({@code border}), drawn with {@code style}. Plain Java.
 */
public record RegionHit(String region, Border border, double borderDistance, BorderStyle style) {
    public boolean inside() {
        return region != null;
    }

    /** True when the column is within the drawn width of its nearest border. */
    public boolean onBorder() {
        return style.kind() != BorderStyle.Kind.NONE && borderDistance < style.halfWidth();
    }
}

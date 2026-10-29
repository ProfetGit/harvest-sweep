package io.github.profetgit.harvestsweep.sweep;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Pure geometry of a sweep (no Minecraft types, so it is unit tested): the band of columns, its order along the blade
 * and the column/Y rule. The server and (later) the client use this one function. Directions are the 8 snapped yaws,
 * 0 = south (+z), growing clockwise seen from above: S, SW, W, NW, N, NE, E, SE.
 */
public final class Arc {
    private static final int[][] FORWARD = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    private Arc() {
    }

    /** One column of the band. u = lateral offset to the player's right, v = depth away from the player, both in blocks. */
    public record Cell(int x, int z, double u, double v) {
    }

    public static int snap(float yawDegrees) {
        return Math.floorMod(Math.round(yawDegrees / 45f), 8);
    }

    public static int forwardX(int dir) {
        return FORWARD[dir][0];
    }

    public static int forwardZ(int dir) {
        return FORWARD[dir][1];
    }

    /**
     * The columns of a width x depth band in direction {@code dir}, anchored at ({@code ox}, {@code oz}), ordered the way
     * the blade travels: from the right edge to the left when {@code fromRight}, depth second. {@code vOffset} moves the
     * band away from the anchor along the view (0 = anchor is the first row, 1 = starts in front of an anchor at the
     * player's feet). The rectangle is rotated with the direction; a block belongs to it when its centre is inside.
     */
    public static List<Cell> cells(int dir, int width, int depth, int ox, int oz, int vOffset, boolean fromRight) {
        int fx = FORWARD[dir][0], fz = FORWARD[dir][1];
        double len = Math.sqrt(fx * fx + fz * fz);
        double fnx = fx / len, fnz = fz / len;
        double rnx = -fnz, rnz = fnx;
        int reach = Math.max(width, depth) + 2;
        List<Cell> out = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double u = dx * rnx + dz * rnz;
                double v = dx * fnx + dz * fnz;
                if (Math.abs(u) < width / 2.0 && v >= vOffset - 0.5 && v < vOffset + depth - 0.5) {
                    out.add(new Cell(ox + dx, oz + dz, u, v));
                }
            }
        }
        Comparator<Cell> byU = Comparator.comparingDouble(c -> Math.round(c.u() * 1e6) / 1e6);
        if (fromRight) byU = byU.reversed();
        out.sort(byU.thenComparingDouble(Cell::v));
        return out;
    }

    /** Keeps the {@code max} cells nearest the anchor (by distance), in blade order. */
    public static List<Cell> capped(List<Cell> cells, int max, int ox, int oz) {
        if (cells.size() <= max) return cells;
        List<Cell> nearest = new ArrayList<>(cells);
        nearest.sort(Comparator.comparingInt(c -> (c.x() - ox) * (c.x() - ox) + (c.z() - oz) * (c.z() - oz)));
        List<Cell> keep = new ArrayList<>(nearest.subList(0, max));
        List<Cell> out = new ArrayList<>();
        for (Cell c : cells) if (keep.contains(c)) out.add(c);
        return out;
    }

    /**
     * Column/Y rule: the ripe crop closest to the clicked crop's Y within +-{@code yRange}; a tie goes to the upper one.
     * Returns the Y, or {@code Integer.MIN_VALUE} when the column has none.
     */
    public static int pickY(int clickedY, int yRange, IntPredicate ripeAt) {
        if (ripeAt.test(clickedY)) return clickedY;
        for (int d = 1; d <= yRange; d++) {
            if (ripeAt.test(clickedY + d)) return clickedY + d;
            if (ripeAt.test(clickedY - d)) return clickedY - d;
        }
        return Integer.MIN_VALUE;
    }

    /** Distinct lateral columns in blade order get their own tick; this is the index of {@code c} among them. */
    public static int[] columnIndex(List<Cell> ordered) {
        int[] idx = new int[ordered.size()];
        int col = -1;
        long last = Long.MIN_VALUE;
        for (int i = 0; i < ordered.size(); i++) {
            long key = Math.round(ordered.get(i).u() * 1e6);
            if (key != last) {
                col++;
                last = key;
            }
            idx[i] = col;
        }
        return idx;
    }

    /** Tick (after the click) at which blade contact happens: 0.4 of the swing length, at least 1. */
    public static int contactTick(int swingTicks, double strikeStart) {
        return Math.max(1, (int) Math.round(swingTicks * strikeStart));
    }

    /** Length of the wave in ticks: the strike window, never shorter than 3. */
    public static int waveTicks(int swingTicks, double strikeStart, double strikeEnd) {
        int c = contactTick(swingTicks, strikeStart);
        int end = (int) Math.round(swingTicks * strikeEnd);
        return Math.max(3, end - c + 1);
    }

    /** Tick offset of column {@code col} of {@code columns} spread evenly over the wave. */
    public static int columnTick(int swingTicks, double strikeStart, double strikeEnd, int col, int columns) {
        int c = contactTick(swingTicks, strikeStart);
        int len = waveTicks(swingTicks, strikeStart, strikeEnd);
        if (columns <= 1) return c;
        return c + (int) Math.round(col * (len - 1) / (double) (columns - 1));
    }
}

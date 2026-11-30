package io.github.profetgit.harvestsweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.profetgit.harvestsweep.sweep.Arc;
import io.github.profetgit.harvestsweep.sweep.Tiers;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ArcTest {
    private static Set<Long> keys(List<Arc.Cell> cells) {
        Set<Long> s = new HashSet<>();
        for (Arc.Cell c : cells) s.add(((long) c.x() << 32) ^ (c.z() & 0xffffffffL));
        return s;
    }

    @Test
    void snapsEightYaws() {
        float[] yaws = {0, 45, 90, 135, 180, -135, -90, -45};
        for (int i = 0; i < 8; i++) {
            assertEquals(i, Arc.snap(yaws[i]), "yaw " + yaws[i]);
            assertEquals(i, Arc.snap(yaws[i] + 20), "yaw " + yaws[i] + "+20");
            assertEquals(i, Arc.snap(yaws[i] - 20), "yaw " + yaws[i] + "-20");
        }
        assertEquals(0, Arc.snap(360f));
        assertEquals(4, Arc.snap(-180f));
    }

    @Test
    void axisBandsHaveTheTierSizesAndContainTheAnchor() {
        int[][] tiers = {{3, 1}, {3, 2}, {5, 2}, {5, 3}, {7, 3}};
        for (int dir = 0; dir < 8; dir += 2) {
            for (int[] t : tiers) {
                List<Arc.Cell> cells = Arc.cells(dir, t[0], t[1], 10, 20, 0, true);
                assertEquals(t[0] * t[1], cells.size(), "dir " + dir + " " + t[0] + "x" + t[1]);
                assertTrue(keys(cells).contains((10L << 32) ^ 20L), "anchor in band, dir " + dir);
            }
        }
    }

    @Test
    void southBandReachesAwayFromThePlayerAndStartsAtTheRightEdge() {
        // facing south (+z): the player's right is west (-x), the band reaches toward +z
        List<Arc.Cell> cells = Arc.cells(0, 3, 2, 0, 0, 0, true);
        assertEquals(6, cells.size());
        assertEquals(-1, cells.get(0).x(), "right-handed blade starts at the player's right (west, x -1)");
        assertEquals(0, cells.get(0).z());
        assertEquals(1, cells.get(1).z(), "depth second");
        assertEquals(1, cells.get(cells.size() - 1).x(), "ends at the left edge");
        for (Arc.Cell c : cells) assertTrue(c.z() >= 0 && c.z() <= 1, "reaches away, not behind");
    }

    @Test
    void leftHandIsTheMirror() {
        for (int dir = 0; dir < 8; dir++) {
            List<Arc.Cell> r = Arc.cells(dir, 5, 2, 0, 0, 0, true);
            List<Arc.Cell> l = Arc.cells(dir, 5, 2, 0, 0, 0, false);
            assertEquals(keys(r), keys(l), "same band for dir " + dir);
            assertEquals(r.getFirst().u(), -l.getFirst().u(), 1e-9, "first cell on opposite sides, dir " + dir);
            assertTrue(r.getFirst().u() > 0 && r.getLast().u() < 0);
        }
    }

    @Test
    void everyYawKeepsTheAnchorAndNeverGoesBehind() {
        for (int dir = 0; dir < 8; dir++) {
            for (int[] t : new int[][] {{3, 1}, {7, 3}}) {
                List<Arc.Cell> cells = Arc.cells(dir, t[0], t[1], 0, 0, 0, true);
                assertTrue(keys(cells).contains(0L), "anchor, dir " + dir);
                for (Arc.Cell c : cells) assertTrue(c.v() > -0.5, "dir " + dir + " cell " + c);
                // a rotated rectangle of the same area: roughly width x depth blocks
                assertTrue(Math.abs(cells.size() - t[0] * t[1]) <= Math.max(3, t[0] * t[1] / 3), "dir " + dir + " size " + cells.size());
            }
        }
    }

    @Test
    void diagonalBandIsSymmetricAboutTheViewAxis() {
        for (int dir = 1; dir < 8; dir += 2) {
            List<Arc.Cell> cells = Arc.cells(dir, 5, 2, 0, 0, 0, true);
            double sum = 0;
            for (Arc.Cell c : cells) sum += c.u();
            assertEquals(0.0, sum, 1e-6, "lateral balance, dir " + dir);
        }
    }

    @Test
    void feetOriginStartsInFrontOfThePlayer() {
        List<Arc.Cell> cells = Arc.cells(0, 3, 1, 0, 0, 1, true);
        assertEquals(3, cells.size());
        for (Arc.Cell c : cells) assertEquals(1, c.z());
    }

    @Test
    void columnYRulePrefersTheClickedYThenUpperOnATie() {
        assertEquals(64, Arc.pickY(64, 1, y -> y == 64 || y == 65));
        assertEquals(65, Arc.pickY(64, 1, y -> y == 65 || y == 63), "tie goes up");
        assertEquals(63, Arc.pickY(64, 1, y -> y == 63));
        assertEquals(Integer.MIN_VALUE, Arc.pickY(64, 1, y -> y == 66 || y == 62));
        assertEquals(66, Arc.pickY(64, 2, y -> y == 66 || y == 62), "wider range, upper first");
        assertEquals(Integer.MIN_VALUE, Arc.pickY(64, 0, y -> y == 65));
    }

    @Test
    void tierPicksTheStrongestTagElseNone() {
        assertEquals(5, Tiers.pick(t -> t == 5));
        assertEquals(4, Tiers.pick(t -> t == 4 || t == 1));
        assertEquals(1, Tiers.pick(t -> t == 1));
        assertEquals(6, Tiers.pick(t -> t == 6 || t == 1), "gold over wood");
        assertEquals(7, Tiers.pick(t -> t == 7 || t == 2), "copper over stone");
        assertEquals(3, Tiers.pick(t -> t == 3 || t == 7), "iron over copper");
        assertEquals(0, Tiers.pick(t -> false));
    }

    @Test
    void untaggedHoesAreSizedByMaterialThenDurability() {
        assertEquals(Tiers.IRON, Tiers.infer("incorrect_for_iron_tool", 5000), "the material tag wins over durability");
        assertEquals(Tiers.GOLD, Tiers.infer("incorrect_for_gold_tool", 32));
        assertEquals(Tiers.NETHERITE, Tiers.infer("incorrect_for_netherite_tool", 10));
        assertEquals(Tiers.WOOD, Tiers.infer("incorrect_for_bronze_tool", 60));
        assertEquals(Tiers.STONE, Tiers.infer("", 131));
        assertEquals(Tiers.COPPER, Tiers.infer("", 200));
        assertEquals(Tiers.IRON, Tiers.infer("", 400));
        assertEquals(Tiers.DIAMOND, Tiers.infer("", 1561));
        assertEquals(Tiers.NETHERITE, Tiers.infer("", 4000));
        assertEquals(Tiers.NETHERITE, Tiers.infer("", 0), "unbreakable");
    }

    @Test
    void clampsAreOddWidthAndBoundedDepth() {
        assertEquals(1, Config.clampWidth(0));
        assertEquals(3, Config.clampWidth(4));
        assertEquals(9, Config.clampWidth(99));
        assertEquals(7, Config.clampWidth(7));
        assertEquals(1, Config.clampDepth(-3));
        assertEquals(5, Config.clampDepth(9));
        Config c = new Config();
        c.width = new int[] {2, 3, 5, 5, 12};
        c.depth = new int[] {0, 2, 2, 3, 9};
        c.cooldownTicks = -4;
        c.clamp();
        assertEquals(0, c.cooldownTicks);
        assertEquals(1, c.width[0]);
        assertEquals(9, c.width[4]);
        assertEquals(5, c.depth[4]);
        assertEquals(1, c.depth[0]);
        assertEquals(7, c.width.length);
        assertEquals(c.width[0], c.width[5], "an old file's gold keeps wood's size");
        assertEquals(c.depth[1], c.depth[6], "an old file's copper keeps stone's size");
    }

    @Test
    void waveTimingScalesWithSwingLengthAndNeverRunsShorterThanThreeTicks() {
        // 6-tick swing: contact at 0.4 S = 2, wave covers 2..4
        assertEquals(2, Arc.contactTick(6, 0.4));
        assertEquals(3, Arc.waveTicks(6, 0.4, 0.7));
        assertEquals(2, Arc.columnTick(6, 0.4, 0.7, 0, 7));
        assertEquals(4, Arc.columnTick(6, 0.4, 0.7, 6, 7));
        for (int s = 1; s <= 20; s++) {
            assertTrue(Arc.waveTicks(s, 0.4, 0.7) >= 3, "swing " + s);
            assertTrue(Arc.contactTick(s, 0.4) >= 1);
            int last = Arc.columnTick(s, 0.4, 0.7, 6, 7);
            assertEquals(Arc.contactTick(s, 0.4) + Arc.waveTicks(s, 0.4, 0.7) - 1, last, "swing " + s);
        }
        int[] idx = Arc.columnIndex(Arc.cells(0, 5, 3, 0, 0, 0, true));
        assertEquals(0, idx[0]);
        assertEquals(4, idx[idx.length - 1]);
    }
}

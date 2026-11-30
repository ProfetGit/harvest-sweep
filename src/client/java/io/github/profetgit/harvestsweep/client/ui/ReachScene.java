package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.client.anim.Curves;
import io.github.profetgit.harvestsweep.sweep.Arc;
import io.github.profetgit.profetsettings.Ctx;
import io.github.profetgit.profetsettings.Gfx;
import io.github.profetgit.profetsettings.Preview;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * The field from above: the player aims at a crop, right-clicks, and the crops one swing of a hoe tier takes turn into
 * seedlings in the order the blade reaches them. The cut patch stays on show, so its size and where it starts can be read.
 */
final class ReachScene extends Preview {
    private static final String[] HOES = {"wooden_hoe", "stone_hoe", "iron_hoe", "diamond_hoe", "netherite_hoe", "golden_hoe", "copper_hoe"};
    private static final int COLS = 9, ROWS = 5, CELL = 18, SWING = 6;
    private static final float PERIOD = 3200, AIM = 450, CLICK = 700, BACK = 2500;

    private final int tier;
    /** The aimed crop: columns right of the player, rows beyond the one directly in front. */
    private final int aimCol, aimRow;

    ReachScene(int tier, int aimCol, int aimRow) {
        this.tier = tier;
        this.aimCol = aimCol;
        this.aimRow = aimRow;
    }

    @Override
    public void render(Gfx g, Ctx c, int x, int y, int w, int h) {
        Config cfg = Config.get();
        int width = cfg.width[tier - 1], depth = cfg.depth[tier - 1];
        float t = clock(c, java.util.Objects.hash(width, depth, cfg.arcOrigin, cfg.sweep), PERIOD);
        int ox = x + (w - FieldStage.W) / 2;
        FieldStage.backdrop(g, ox, y);
        int gx = ox + (FieldStage.W - COLS * CELL) / 2, gy = y + 12;
        boolean feet = "feet".equals(cfg.arcOrigin);
        // facing north: the player stands at (0, 0) under the grid, row r is r + 1 blocks away, the player's right is +x
        int ax = feet ? 0 : aimCol, az = feet ? 0 : -(aimRow + 1);
        List<Arc.Cell> band = Arc.cells(Arc.snap(180f), width, depth, ax, az, feet ? 1 : 0, true);
        int[] column = Arc.columnIndex(band);
        int columns = column[column.length - 1] + 1;
        for (int col = 0; col < COLS; col++) {
            for (int row = 0; row < ROWS; row++) {
                int px = gx + col * CELL, py = gy + (ROWS - 1 - row) * CELL;
                int hit = -1;
                for (int i = 0; i < band.size(); i++) {
                    if (band.get(i).x() == col - COLS / 2 && -band.get(i).z() - 1 == row) hit = i;
                }
                g.blit(FieldStage.block("farmland_moist"), px, py, 0, 0, CELL, CELL, 16, 16, 16, 16, 0xFFFFFFFF);
                float at = hit >= 0 && cfg.sweep ? CLICK + Arc.columnTick(SWING, cfg.strikeStart, cfg.strikeEnd, column[hit], columns) * CropShow.MS : -1;
                if (at < 0 || t < at) {
                    crop(g, px, py, 7, 1f);
                } else if (t >= BACK) {
                    crop(g, px, py, Math.min(7, (int) ((t - BACK) / 500f * 8)), 1f);
                } else {
                    float age = (t - at) / CropShow.MS;
                    crop(g, px, py, 0, 1f);
                    if (age < 4f) crop(g, px, py, 7, 1f + 0.15f * (float) Math.sin(Math.PI * age / 4f) - Curves.smooth((age - 2f) / 2f));
                }
            }
        }
        // the player below the field, with this tier's hoe
        int mid = gx + (COLS / 2) * CELL + CELL / 2, base = gy + ROWS * CELL + 5;
        PlayerFaceExtractor.extractRenderState(g.g, skin(g), mid - 8, base, 16);
        FieldStage.sprite(g, FieldStage.item(HOES[tier - 1]), mid + 22, base + 8, 20, 0f, 1f);
        // the aim: the game's crosshair slides from just above the player onto the crop, with the game's block outline
        float u = step(t, 0, AIM);
        int tx = mid + aimCol * CELL, ty = gy + (ROWS - 1 - aimRow) * CELL + CELL / 2;
        int cx = Math.round(lerp(mid, tx, u)), cy = Math.round(lerp(base - 12, ty, u));
        if (t >= AIM && t < BACK) g.frame(tx - CELL / 2, ty - CELL / 2, CELL, CELL, 0xFF000000);
        crosshair(g, cx, cy);
        g.binding(Minecraft.getInstance().options.keyUse, ox + 164, base, c.sz.fs, t >= CLICK - 40 && t < CLICK + 140);
        if (!cfg.sweep) FieldStage.note(g, x, y, w, h, I18n.get("harvestsweep.preview.off.sweep"));
    }

    private static void crosshair(Gfx g, int cx, int cy) {
        // a black backing: the thin white cross is lost on ripe wheat
        g.rect(cx - 6, cy - 2, 13, 5, 0xB0000000);
        g.rect(cx - 2, cy - 6, 5, 13, 0xB0000000);
        g.rect(cx - 5, cy - 1, 11, 3, 0xFFF4F4F4);
        g.rect(cx - 1, cy - 5, 3, 11, 0xFFF4F4F4);
    }

    private Supplier<PlayerSkin> skin;

    private PlayerSkin skin(Gfx g) {
        if (skin == null) skin = g.mc.getSkinManager().createLookup(g.mc.getGameProfile(), false);
        return skin.get();
    }

    private static void crop(Gfx g, int px, int py, int stage, float scale) {
        if (scale <= 0.02f) return;
        g.push();
        g.translate(px + CELL / 2f, py + CELL / 2f);
        g.scale(scale, scale);
        g.blit(FieldStage.block("wheat_stage" + stage), -CELL / 2, -CELL / 2, 0, 0, CELL, CELL, 16, 16, 16, 16, 0xFFFFFFFF);
        g.pop();
    }
}

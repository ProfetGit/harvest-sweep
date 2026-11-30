package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.harvestsweep.sweep.Arc;
import io.github.profetgit.profetsettings.Ctx;
import io.github.profetgit.profetsettings.Gfx;
import io.github.profetgit.profetsettings.Preview;
import net.minecraft.client.resources.language.I18n;

/** A hoe sweeping three columns of ripe wheat, at the real swing's speed, in the chosen harvest style. */
final class HarvestScene extends Preview {
    private static final int SWING = 6, COLS = 3, ROWS = 2;
    private static final float START = 700, POP_LAG = 120;

    private final boolean alwaysPop;
    private final CropShow show = new CropShow();

    HarvestScene(boolean alwaysPop) {
        this.alwaysPop = alwaysPop;
    }

    @Override
    public void render(Gfx g, Ctx c, int x, int y, int w, int h) {
        ClientConfig client = ClientConfig.get();
        Config cfg = Config.get();
        String style = alwaysPop ? "pop" : client.harvestAnimation;
        float strength = client.popStrength / 100f;
        float t = clock(c, java.util.Objects.hash(style, client.popStrength, cfg.sweep), CropShow.PERIOD);
        boolean sweeping = cfg.sweep;
        int ox = x + (w - FieldStage.W) / 2;
        FieldStage.backdrop(g, ox, y);
        // block (0, 0) is the middle of the patch: columns along x, two rows along z
        FieldStage f = new FieldStage(g, ox + 99 - 0.25f * 25, y + 82, 25);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) f.soil(col - 1, row - 0.5, 0.42f);
        }
        float[] at = new float[COLS];
        for (int col = 0; col < COLS; col++) {
            // the blade comes from the right: the first column is the rightmost
            at[col] = sweeping ? START + Arc.columnTick(SWING, cfg.strikeStart, cfg.strikeEnd, COLS - 1 - col, COLS) * CropShow.MS : -1;
        }
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) show.crop(f, col - 1, row - 0.5, t, at[col], style, strength, 11L + col * 7 + row);
        }
        f.flush();
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) show.bits(f, col - 1, row - 0.5, t, at[col], style, strength, 11L + col * 7 + row);
        }
        // a popping crop bursts a few ticks after the strike: the blade passes each column as it jumps, not before
        hoe(g, f, sweeping && style.equals("pop") ? t - POP_LAG : t, sweeping, at);
        if (!sweeping) FieldStage.note(g, x, y, w, h, I18n.get("harvestsweep.preview.off.sweep"));
        else if (style.equals("off")) FieldStage.note(g, x, y, w, h, I18n.get("harvestsweep.preview.off.animation"));
    }

    /** The hoe: drawn back on the right, then across the columns as each one is harvested, and away. */
    private void hoe(Gfx g, FieldStage f, float t, boolean sweeping, float[] at) {
        float restX = f.sx(2.0, 0.6), restY = f.sy(2.0, 0.9, 0.6);
        float x = restX, y = restY, turn = 0.35f;
        float first = START + Arc.contactTick(SWING, 0.4) * CropShow.MS;
        float last = sweeping ? at[0] : first + 100;
        float endX = f.sx(-1.7, 0.9), endY = f.sy(-1.7, 0.9, 0.9);
        if (!sweeping) {
            // a right-click that does nothing: a short dip
            float k = Math.max(0, 1 - Math.abs(t - first) / 180f);
            y += 7 * k;
            turn -= 0.35f * k;
        } else if (t >= START - 250 && t < last + 120) {
            if (t < START) {
                float u = step(t, START - 250, 250);
                x = restX + 8 * u;
                y = restY - 6 * u;
                turn = 0.35f + 0.55f * u;
            } else {
                float u = Math.min(1f, (t - START) / (last + 120 - START));
                x = lerp(restX + 8, endX, u);
                y = lerp(restY - 6, endY, u) + 22 * (float) Math.sin(Math.PI * u);
                turn = lerp(0.9f, -1.5f, u);
            }
        } else if (t >= last + 120 && t < CropShow.GROW_BACK) {
            float u = step(t, last + 250, 500);
            x = lerp(endX, restX, u);
            y = lerp(endY, restY, u) - 26 * (float) Math.sin(Math.PI * u);
            turn = lerp(-1.5f, 0.35f, u);
        }
        FieldStage.sprite(g, FieldStage.item("netherite_hoe"), x, y, 30, turn, 1f);
    }
}

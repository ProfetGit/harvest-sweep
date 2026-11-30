package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.harvestsweep.Config;
import io.github.profetgit.harvestsweep.client.ClientConfig;
import io.github.profetgit.profetsettings.Ctx;
import io.github.profetgit.profetsettings.Gfx;
import io.github.profetgit.profetsettings.Preview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** One ripe crop picked with a right-click of the empty hand. */
final class HandScene extends Preview {
    private static final float CLICK = 700;

    private final CropShow show = new CropShow();

    @Override
    public void render(Gfx g, Ctx c, int x, int y, int w, int h) {
        ClientConfig client = ClientConfig.get();
        boolean on = Config.get().single;
        String style = client.harvestAnimation;
        float strength = client.popStrength / 100f;
        float t = clock(c, java.util.Objects.hash(style, client.popStrength, on), CropShow.PERIOD);
        int ox = x + (w - FieldStage.W) / 2;
        FieldStage.backdrop(g, ox, y);
        FieldStage f = new FieldStage(g, ox + 99, y + 93, 31);
        f.soil(0, 0, 0.42f);
        float at = on ? CLICK : -1;
        show.crop(f, 0, 0, t, at, style, strength, 5L);
        f.flush();
        show.bits(f, 0, 0, t, at, style, strength, 5L);
        g.binding(Minecraft.getInstance().options.keyUse, ox + 164, y + 96, c.sz.fs, t >= CLICK - 40 && t < CLICK + 140);
        if (!on) FieldStage.note(g, x, y, w, h, I18n.get("harvestsweep.preview.off.single"));
        else if (style.equals("off")) FieldStage.note(g, x, y, w, h, I18n.get("harvestsweep.preview.off.animation"));
    }
}

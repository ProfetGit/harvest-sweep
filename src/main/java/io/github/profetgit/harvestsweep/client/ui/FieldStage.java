package io.github.profetgit.harvestsweep.client.ui;

import io.github.profetgit.profetsettings.Gfx;
import io.github.profetgit.profetsettings.Rows;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/**
 * Drawing for the settings previews: farmland and crops seen from the corner, in a soft pool of light on the box's own
 * dark. Every texture is the player's own (resource packs apply). Block space: 1 = a block, +x runs to the lower right,
 * +z to the lower left, y up from the top of the soil.
 */
final class FieldStage {
    static final int W = 198, H = 150;
    /** Pixels of texture the vanilla crop model sits below the top of its block. */
    private static final float SINK = 1f / 16f;

    final Gfx g;
    private final float cx, cy, hx, hz, tall;
    private final List<Quad> quads = new ArrayList<>();

    private record Quad(Identifier tex, float ox, float oy, float ux, float uy, float vx, float vy, int u, int w, float depth) {
    }

    /** {@code hx}: half the width of one block on screen; ({@code cx}, {@code cy}): where block-space (0, 0, 0) lands. */
    FieldStage(Gfx g, float cx, float cy, float hx) {
        this.g = g;
        this.cx = cx;
        this.cy = cy;
        this.hx = hx;
        this.hz = hx / 2;
        this.tall = hx * 1.22f;
    }

    static Identifier block(String name) {
        return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
    }

    static Identifier item(String name) {
        return Identifier.withDefaultNamespace("textures/item/" + name + ".png");
    }

    private static Identifier art(String name) {
        return Identifier.fromNamespaceAndPath("harvestsweep", "textures/gui/preview/" + name + ".png");
    }

    static void backdrop(Gfx g, int x, int y) {
        g.pushTranslate(x, y);
        g.scale(0.5f, 0.5f);
        g.blit(art("glow"), 0, 0, 0, 0, W * 2, H * 2, W * 2, H * 2, 0xFFFFFFFF);
        g.pop();
    }

    float sx(double x, double z) {
        return (float) (cx + (x - z) * hx);
    }

    float sy(double x, double y, double z) {
        return (float) (cy + (x + z) * hz - y * tall);
    }

    private void parallelogram(Identifier tex, float ox, float oy, float ux, float uy, float vx, float vy, int tw, int th, int tint) {
        g.push();
        g.mul(new Matrix3x2f(ux / tw, uy / tw, vx / th, vy / th, ox, oy));
        g.blit(tex, 0, 0, 0, 0, tw, th, tw, th, tint);
        g.pop();
    }

    /** A slab of farmland whose top centre is at block-space (x, 0, z), {@code deep} blocks tall. */
    void soil(double x, double z, float deep) {
        float bx = sx(x - 0.5, z - 0.5), by = sy(x - 0.5, 0, z - 0.5);
        float rx = sx(x + 0.5, z - 0.5), ry = sy(x + 0.5, 0, z - 0.5);
        float lx = sx(x - 0.5, z + 0.5), ly = sy(x - 0.5, 0, z + 0.5);
        float fx = sx(x + 0.5, z + 0.5), fy = sy(x + 0.5, 0, z + 0.5);
        float drop = deep * tall;
        parallelogram(block("farmland_moist"), bx, by, rx - bx, ry - by, lx - bx, ly - by, 16, 16, 0xFFFFF5E3);
        parallelogram(art("shade_top"), bx, by, rx - bx, ry - by, lx - bx, ly - by, 64, 64, 0xFFFFFFFF);
        parallelogram(block("dirt"), lx, ly, fx - lx, fy - ly, 0, drop, 16, 16, 0xFFD2C2BC);
        parallelogram(art("shade_left"), lx, ly, fx - lx, fy - ly, 0, drop, 64, 80, 0xFFFFFFFF);
        parallelogram(block("dirt"), fx, fy, rx - fx, ry - fy, 0, drop, 16, 16, 0xFF918AA3);
        parallelogram(art("shade_right"), fx, fy, rx - fx, ry - fy, 0, drop, 64, 80, 0xFFFFFFFF);
    }

    /**
     * Queues the vanilla crop model (four planes in a hash) at block (x, z): scaled {@code wide} x {@code high} about its
     * base, turned {@code yaw}, tipped {@code lean} radians toward ({@code dx}, {@code dz}), base raised {@code lift} and
     * pushed {@code slide} along that direction.
     */
    void crop(Identifier tex, double x, double z, float wide, float high, float lift, float yaw, float lean, float dx, float dz, float slide) {
        if (wide <= 0.002f || high <= 0.002f) return;
        float[][] cuts = {{0f, 0.25f}, {0.25f, 0.75f}, {0.75f, 1f}};
        for (int plane = 0; plane < 4; plane++) {
            boolean alongX = plane < 2;
            float off = plane % 2 == 0 ? -0.25f : 0.25f;
            for (float[] c : cuts) {
                float a = c[0] - 0.5f, b = c[1] - 0.5f;
                // along z the texture runs from the lower left to the upper right
                float[] tl = alongX ? new float[] {a, 1 - SINK, off} : new float[] {off, 1 - SINK, -a};
                float[] tr = alongX ? new float[] {b, 1 - SINK, off} : new float[] {off, 1 - SINK, -b};
                float[] bl = alongX ? new float[] {a, -SINK, off} : new float[] {off, -SINK, -a};
                float[] mid = {(tl[0] + tr[0]) / 2, 0.4f, (tl[2] + tr[2]) / 2};
                place(tl, wide, high, lift, yaw, lean, dx, dz, slide);
                place(tr, wide, high, lift, yaw, lean, dx, dz, slide);
                place(bl, wide, high, lift, yaw, lean, dx, dz, slide);
                place(mid, wide, high, lift, yaw, lean, dx, dz, slide);
                float x0 = sx(x + tl[0], z + tl[2]), y0 = sy(x + tl[0], tl[1], z + tl[2]);
                float x1 = sx(x + tr[0], z + tr[2]), y1 = sy(x + tr[0], tr[1], z + tr[2]);
                float x2 = sx(x + bl[0], z + bl[2]), y2 = sy(x + bl[0], bl[1], z + bl[2]);
                int u = Math.round(c[0] * 16), w = Math.round((c[1] - c[0]) * 16);
                float ux = (x1 - x0) / w, uy = (y1 - y0) / w, vx = (x2 - x0) / 16, vy = (y2 - y0) / 16;
                float det = ux * vy - uy * vx;
                if (Math.abs(det) < 1e-4f) continue;
                float ox = x0 - ux * u, oy = y0 - uy * u;
                if (det < 0) {
                    // a mirrored quad is culled in GUI drawing: run the texture the other way (the plane's back)
                    ox = x1 + ux * u;
                    oy = y1 + uy * u;
                    ux = -ux;
                    uy = -uy;
                }
                quads.add(new Quad(tex, ox, oy, ux, uy, vx, vy, u, w, (float) (x + z + mid[0] + mid[2])));
            }
        }
    }

    private static void place(float[] p, float wide, float high, float lift, float yaw, float lean, float dx, float dz, float slide) {
        float x = p[0] * wide, y = p[1] * high, z = p[2] * wide;
        if (yaw != 0f) {
            float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
            float nx = x * c + z * s;
            z = -x * s + z * c;
            x = nx;
        }
        if (lean != 0f) {
            // tip toward (dx, dz): the part along that direction turns with the height
            float c = (float) Math.cos(lean), s = (float) Math.sin(lean);
            float along = x * dx + z * dz;
            float na = along * c + y * s;
            y = -along * s + y * c;
            x += (na - along) * dx;
            z += (na - along) * dz;
        }
        p[0] = x + dx * slide;
        p[1] = y + lift;
        p[2] = z + dz * slide;
    }

    /** Draws every queued crop, back to front. */
    void flush() {
        quads.sort(Comparator.comparingDouble(Quad::depth));
        for (Quad q : quads) {
            g.push();
            g.mul(new Matrix3x2f(q.ux(), q.uy(), q.vx(), q.vy(), q.ox(), q.oy()));
            g.blit(q.tex(), q.u(), 0, q.u(), 0, q.w(), 16, 16, 16, 0xFFFFFFFF);
            g.pop();
        }
        quads.clear();
    }

    /** A small square bit of {@code tex} at block-space (x, y, z), {@code size} GUI pixels. */
    void bit(Identifier tex, double x, double y, double z, float size, int u, int v, float alpha) {
        if (size < 0.8f || alpha <= 0.01f) return;
        g.push();
        g.translate(sx(x, z) - size / 2, sy(x, y, z) - size / 2);
        g.scale(size / 4, size / 4);
        g.blit(tex, 0, 0, u, v, 4, 4, 16, 16, ((int) (Math.min(1, alpha) * 255) << 24) | 0xE8DCC8);
        g.pop();
    }

    /** The game's small gust puff over block-space (x, y, z); {@code age} 0..1 plays its frames once. */
    void puff(double x, double y, double z, float age) {
        if (age < 0f || age >= 1f) return;
        float size = hx * 0.75f;
        g.push();
        g.translate(sx(x, z) - size / 2, sy(x, y, z) - size / 2);
        g.scale(size / 8, size / 8);
        g.blit(Identifier.withDefaultNamespace("textures/particle/small_gust_" + (int) (age * 7) + ".png"), 0, 0, 0, 0, 8, 8, 8, 8, 0xFFFFFFFF);
        g.pop();
    }

    /** An item's own texture, {@code size} GUI pixels, centred on (x, y) and turned {@code radians}. */
    static void sprite(Gfx g, Identifier tex, float x, float y, float size, float radians, float alpha) {
        if (alpha <= 0.01f) return;
        g.push();
        g.translate(x, y);
        g.rotate(radians);
        g.scale(size / 16, size / 16);
        g.blit(tex, -8, -8, 0, 0, 16, 16, 16, 16, ((int) (Math.min(1, alpha) * 255) << 24) | 0xFFFFFF);
        g.pop();
    }

    /** The one line of text a preview may show: why it plays vanilla. */
    static void note(Gfx g, int x, int y, int w, int h, String line) {
        List<String> lines = Rows.wrap(g, line, w - 8, 2);
        int top = y + h - 3 - lines.size() * 10;
        for (int i = 0; i < lines.size(); i++) g.vanilla(lines.get(i), x + (w - g.vanillaWidth(lines.get(i))) / 2, top + i * 10 + 1, 0xFFF0A566, true);
    }
}

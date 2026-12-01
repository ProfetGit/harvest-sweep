package io.github.profetgit.harvestsweep.client.compat;

import io.github.profetgit.harvestsweep.platform.Platform;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Iris, by reflection (no dependency). Under a shader pack the crop copies go through the moving-block pipeline (the pack's
 * terrain program) and each gets the block id Iris gives chunk meshes, so the pack lights it like the crop in the field:
 * drawn as an entity it missed the pack's plant glow and showed dark olive against pale wheat.
 */
public final class Iris {
    private static final Logger LOG = LoggerFactory.getLogger("harvestsweep");
    // Oculus is Iris on Forge: same classes, another mod id
    private static final boolean PRESENT = Platform.get().isModLoaded("iris") || Platform.get().isModLoaded("oculus");
    private static MethodHandle inUse, stateIds, idOf, beginBlock, endBlock, separateAo;
    private static Class<?> sensitive;
    /** Iris before 1.8 (1.20.1) takes the id as a short and keeps it on the buffer until endBlock. */
    private static boolean shortIds;
    private static boolean tried, failed;
    private static BlockState tagState;
    private static BlockPos tagPos;
    /** Test probe: buffers that got a block id. */
    public static int tagged;

    private Iris() {
    }

    private static boolean ready() {
        if (!PRESENT || failed) return false;
        if (!tried) {
            tried = true;
            try {
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instance = l.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
                inUse = l.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
                Class<?> w = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
                Object settings = w.getField("INSTANCE").get(null);
                stateIds = l.findVirtual(w, "getBlockStateIds", MethodType.methodType(Class.forName("it.unimi.dsi.fastutil.objects.Object2IntMap"))).bindTo(settings);
                separateAo = l.findVirtual(w, "shouldUseSeparateAo", MethodType.methodType(boolean.class)).bindTo(settings);
                idOf = l.findVirtual(Class.forName("it.unimi.dsi.fastutil.objects.Object2IntFunction"), "getOrDefault", MethodType.methodType(int.class, Object.class, int.class));
                sensitive = Class.forName("net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder");
                try {
                    beginBlock = l.findVirtual(sensitive, "beginBlock", MethodType.methodType(void.class, int.class, byte.class, byte.class, int.class, int.class, int.class));
                } catch (NoSuchMethodException e) {
                    beginBlock = l.findVirtual(sensitive, "beginBlock", MethodType.methodType(void.class, short.class, short.class, int.class, int.class, int.class));
                    endBlock = l.findVirtual(sensitive, "endBlock", MethodType.methodType(void.class));
                    shortIds = true;
                }
            } catch (Throwable t) {
                fail(t);
            }
        }
        return !failed;
    }

    private static void fail(Throwable t) {
        failed = true;
        LOG.warn("Harvest Sweep: can't match this Iris version's crop lighting ({})", t.toString());
    }

    /** Test probe: a shader mod is installed that this class could not hook into. */
    public static boolean broken() {
        return PRESENT && !ready();
    }

    public static boolean shaders() {
        if (!ready()) return false;
        try {
            return (boolean) inUse.invoke();
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    private static Boolean idAsFloat;

    /**
     * Iris 1.10 (1.21.9-1.21.11) leaves a pack's {@code mc_Entity} a float outside chunk meshes while the game feeds the element
     * as an integer, so the block id never arrives. True while that is so: an Iris whose transformer handles the name itself
     * (26.1 on) is left alone.
     */
    public static boolean feedsBlockIdAsFloat() {
        if (idAsFloat == null) {
            idAsFloat = false;
            if (PRESENT) {
                try {
                    Class<?> c = Class.forName("net.irisshaders.iris.pipeline.transform.transformer.VanillaTransformer", false, Iris.class.getClassLoader());
                    try (java.io.InputStream in = c.getResourceAsStream("VanillaTransformer.class")) {
                        idAsFloat = in != null && !new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("mc_Entity");
                    }
                } catch (Throwable t) {
                    LOG.warn("Harvest Sweep: can't check this Iris version's crop lighting ({})", t.toString());
                }
            }
        }
        return idAsFloat;
    }

    /** The crop copy being tesselated (null when none), for {@link #tag}. */
    public static void tagging(BlockState state, BlockPos pos) {
        tagState = state;
        tagPos = pos;
    }

    public static VertexConsumer tag(VertexConsumer vc) {
        if (tagState == null || !shaders() || !sensitive.isInstance(vc)) return vc;
        try {
            Object ids = stateIds.invoke();
            if (ids == null) return vc;
            int id = (int) idOf.invoke(ids, tagState, -1);
            if (id < 0) return vc;
            if (shortIds) beginBlock.invoke(vc, (short) id, (short) -1, tagPos.getX() & 15, tagPos.getY() & 15, tagPos.getZ() & 15);
            else beginBlock.invoke(vc, id, (byte) 0, (byte) tagState.getLightEmission(), tagPos.getX() & 15, tagPos.getY() & 15, tagPos.getZ() & 15);
            tagged++;
            //? if >=1.20.5 {
            return (boolean) separateAo.invoke() ? new AoBuffer(vc) : vc;
            //?} else
            /*return vc;*/
        } catch (Throwable t) {
            fail(t);
            return vc;
        }
    }

    /** After the copy's quads: the older Iris would give the buffer's next vertices the same block id. */
    public static void untag(VertexConsumer vc) {
        if (endBlock == null || failed || !sensitive.isInstance(vc)) return;
        try {
            endBlock.invoke(vc);
        } catch (Throwable t) {
            fail(t);
        }
    }
}

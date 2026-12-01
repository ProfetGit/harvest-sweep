package io.github.profetgit.harvestsweep.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.profetgit.harvestsweep.client.compat.Iris;
import io.github.profetgit.harvestsweep.harvest.CropKind;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
//? if >=26.1 {
import io.github.profetgit.harvestsweep.client.mixin.BlockModelRenderStateAccessor;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Vector3fc;
//?} else if >=1.21.9 {
/*import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Vector3fc;
*///?} else {
/*import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
*///?}

/**
 * Where a crop copy is drawn and how: the one place that knows this Minecraft version's block renderer. A copy is either
 * the model's own quads through the entity cutout pipeline with every normal pointing up (entity lighting then gives full
 * brightness, like the crop's unshaded faces in the terrain, so the copy has the field's colour: a plain block model draw
 * is shaded by face direction and showed 10-25 % darker the moment it replaced the crop), or a block drawn the way a
 * piston draws the one it moves. A shader pack needs the latter ({@code compat.Iris}); so do tall plants,
 * whose shaded sides and own offset it draws like the terrain does.
 */
public final class CropDraw {
    private static final class Model {
        final List<BakedQuad> quads = new ArrayList<>();
        int[] tints;
        //? if >=26.1 {
        final BlockModelRenderState rs = new BlockModelRenderState();
        //?}
    }

    private static final Map<BlockState, Model> MODELS = new IdentityHashMap<>();
    private static final Vector3f V = new Vector3f();
    private static Object modelSet;

    private static boolean asBlock(BlockState state) {
        return Iris.shaders() || CropKind.isTall(state) || state.is(Blocks.CACTUS_FLOWER);
    }

    //? if >=26.1 {
    private static final RenderType CUTOUT = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
    private static BlockModelResolver resolver;

    private final SubmitNodeCollector out;

    public CropDraw(SubmitNodeCollector out) {
        this.out = out;
    }

    static int light(ClientLevel level, BlockPos pos) {
        //? if >=26.2 {
        return net.minecraft.util.LightCoordsUtil.getLightCoords(level, pos);
        //?} else
        /*return net.minecraft.client.renderer.LevelRenderer.getLightCoords(level, pos);*/
    }

    public void flush() {
    }

    private static Model model(BlockState state, ClientLevel level, BlockPos at) {
        Minecraft mc = Minecraft.getInstance();
        Object set = mc.getModelManager().getBlockModelSet();
        if (set != modelSet) {
            MODELS.clear();
            modelSet = set;
        }
        Model m = MODELS.get(state);
        if (m != null) return m;
        if (resolver == null) resolver = new BlockModelResolver(mc.getModelManager());
        m = new Model();
        resolver.update(m.rs, state, BlockDisplayContext.create());
        BlockModelRenderStateAccessor a = (BlockModelRenderStateAccessor) m.rs;
        List<BlockStateModelPart> parts = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>(a.harvestsweep$parts() == null ? List.of() : a.harvestsweep$parts());
        if (parts.isEmpty() && !m.rs.isEmpty() && a.harvestsweep$special() == null) {
            mc.getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(42), parts);
        }
        for (BlockStateModelPart part : parts) {
            for (Direction d : Direction.values()) m.quads.addAll(part.getQuads(d));
            m.quads.addAll(part.getQuads(null));
        }
        m.tints = m.rs.tintLayers().toIntArray();
        List<BlockTintSource> sources = mc.getBlockColors().getTintSources(state);
        for (int i = 0; i < m.tints.length && i < sources.size(); i++) {
            BlockTintSource src = sources.get(i);
            if (src != null && level != null && at != null) m.tints[i] = src.colorInWorld(state, level, at) | 0xFF000000;
        }
        MODELS.put(state, m);
        return m;
    }

    /** The copy at the pose's block corner. */
    void crop(ClientLevel level, BlockState state, BlockPos at, PoseStack ps, int light) {
        Model m = model(state, level, at);
        if (!m.quads.isEmpty() && asBlock(state)) {
            //? if >=26.2 {
            out.submitMovingBlock(ps, new Moving(level, state, at), 0);
            //?} else
            /*out.submitMovingBlock(ps, new Moving(level, state, at));*/
            return;
        }
        if (m.quads.isEmpty()) {
            m.rs.submit(ps, out, light, OverlayTexture.NO_OVERLAY, 0);
            return;
        }
        out.submitCustomGeometry(ps, CUTOUT, (pose, vc) -> {
            Matrix4f mat = pose.pose();
            for (BakedQuad q : m.quads) {
                int ti = q.materialInfo().tintIndex();
                int color = ti >= 0 && ti < m.tints.length ? m.tints[ti] : -1;
                for (int v = 0; v < 4; v++) {
                    Vector3fc p = q.position(v);
                    long uv = q.packedUV(v);
                    mat.transformPosition(p.x(), p.y(), p.z(), V);
                    vc.addVertex(V.x, V.y, V.z, color, UVPair.unpackU(uv), UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY, light, 0f, 1f, 0f);
                }
            }
        });
    }

    /** A crop copy drawn the way a piston draws the block it moves. */
    public static final class Moving extends MovingBlockRenderState {
        Moving(ClientLevel level, BlockState state, BlockPos at) {
            blockPos = at;
            randomSeedPos = at;
            blockState = state;
            biome = level.getBiome(at);
            cardinalLighting = level.cardinalLighting();
            lightEngine = level.getLightEngine();
        }
    }
    //?} else if >=1.21.9 {
    /*// back faces culled, as entityCutoutCull does on the newer releases
    private static final RenderType CUTOUT = RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);

    private final SubmitNodeCollector out;

    public CropDraw(SubmitNodeCollector out) {
        this.out = out;
    }

    static int light(ClientLevel level, BlockPos pos) {
        return net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
    }

    public void flush() {
    }

    private static Model model(BlockState state, ClientLevel level, BlockPos at) {
        Minecraft mc = Minecraft.getInstance();
        // a resource reload bakes new models
        Object set = mc.getBlockRenderer().getBlockModel(Blocks.WHEAT.defaultBlockState());
        if (set != modelSet) {
            MODELS.clear();
            modelSet = set;
        }
        Model m = MODELS.get(state);
        if (m != null) return m;
        m = new Model();
        for (BlockModelPart part : mc.getBlockRenderer().getBlockModel(state).collectParts(RandomSource.create(42))) {
            for (Direction d : Direction.values()) m.quads.addAll(part.getQuads(d));
            m.quads.addAll(part.getQuads(null));
        }
        int max = -1;
        for (BakedQuad q : m.quads) max = Math.max(max, q.tintIndex());
        m.tints = new int[max + 1];
        for (int i = 0; i <= max; i++) m.tints[i] = mc.getBlockColors().getColor(state, level, at, i) | 0xFF000000;
        MODELS.put(state, m);
        return m;
    }

    // The copy at the pose's block corner.
    void crop(ClientLevel level, BlockState state, BlockPos at, PoseStack ps, int light) {
        Model m = model(state, level, at);
        if (!m.quads.isEmpty() && asBlock(state)) {
            // Meshed here, not through submitMovingBlock: Fabric's renderer API draws those in a loop of its own and NeoForge
            // calls the mesher differently, so a mixin could not put a shader pack's block id on the buffer.
            Moving moving = new Moving(level, state, at);
            out.submitCustomGeometry(ps, ItemBlockRenderTypes.getMovingBlockRenderType(state), (pose, vc) -> {
                BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
                PoseStack local = new PoseStack();
                local.last().set(pose);
                Iris.tagging(state, at);
                blocks.getModelRenderer().tesselateBlock(moving, blocks.getBlockModel(state).collectParts(RandomSource.create(state.getSeed(at))), state, at, local,
                    Iris.tag(vc), false, OverlayTexture.NO_OVERLAY);
                Iris.tagging(null, null);
                Iris.untag(vc);
            });
            return;
        }
        if (m.quads.isEmpty()) {
            out.submitBlock(ps, state, light, OverlayTexture.NO_OVERLAY, 0);
            return;
        }
        out.submitCustomGeometry(ps, CUTOUT, (pose, vc) -> {
            Matrix4f mat = pose.pose();
            for (BakedQuad q : m.quads) {
                int ti = q.tintIndex();
                int color = ti >= 0 && ti < m.tints.length ? m.tints[ti] : -1;
                for (int v = 0; v < 4; v++) {
                    Vector3fc p = q.position(v);
                    long uv = q.packedUV(v);
                    mat.transformPosition(p.x(), p.y(), p.z(), V);
                    vc.addVertex(V.x, V.y, V.z, color, UVPair.unpackU(uv), UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY, light, 0f, 1f, 0f);
                }
            }
        });
    }

    // A crop copy drawn the way a piston draws the block it moves.
    public static final class Moving extends MovingBlockRenderState {
        Moving(ClientLevel level, BlockState state, BlockPos at) {
            blockPos = at;
            randomSeedPos = at;
            blockState = state;
            biome = level.getBiome(at);
            this.level = level;
        }
    }
    *///?} else {
    /*// back faces culled, as entityCutoutCull does on the newer releases
    private static final RenderType CUTOUT = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);

    private final MultiBufferSource.BufferSource out;
    private final List<RenderType> used = new ArrayList<>(3);

    public CropDraw(MultiBufferSource.BufferSource out) {
        this.out = out;
    }

    static int light(ClientLevel level, BlockPos pos) {
        return net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
    }

    // Immediate mode: what this pass queued is drawn now, while the level's matrices and lighting are still set.
    public void flush() {
        for (RenderType type : used) out.endBatch(type);
        used.clear();
    }

    private VertexConsumer buffer(RenderType type) {
        if (!used.contains(type)) used.add(type);
        return out.getBuffer(type);
    }

    private static Model model(BlockState state, ClientLevel level, BlockPos at) {
        Minecraft mc = Minecraft.getInstance();
        // a resource reload bakes new models
        Object set = mc.getBlockRenderer().getBlockModel(Blocks.WHEAT.defaultBlockState());
        if (set != modelSet) {
            MODELS.clear();
            modelSet = set;
        }
        Model m = MODELS.get(state);
        if (m != null) return m;
        m = new Model();
        BakedModel baked = mc.getBlockRenderer().getBlockModel(state);
        RandomSource random = RandomSource.create();
        for (Direction d : Direction.values()) {
            random.setSeed(42);
            m.quads.addAll(baked.getQuads(state, d, random));
        }
        random.setSeed(42);
        m.quads.addAll(baked.getQuads(state, null, random));
        int max = -1;
        for (BakedQuad q : m.quads) max = Math.max(max, q.getTintIndex());
        m.tints = new int[max + 1];
        for (int i = 0; i <= max; i++) m.tints[i] = mc.getBlockColors().getColor(state, level, at, i) | 0xFF000000;
        MODELS.put(state, m);
        return m;
    }

    // The copy at the pose's block corner.
    void crop(ClientLevel level, BlockState state, BlockPos at, PoseStack ps, int light) {
        Model m = model(state, level, at);
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        if (!m.quads.isEmpty() && asBlock(state)) {
            VertexConsumer raw = buffer(ItemBlockRenderTypes.getMovingBlockRenderType(state));
            Iris.tagging(state, at);
            VertexConsumer vc = Iris.tag(raw);
            Iris.tagging(null, null);
            // the mesher moves the pose by the block's own offset and leaves it there
            ps.pushPose();
            blocks.getModelRenderer().tesselateBlock(level, blocks.getBlockModel(state), state, at, ps, vc, false, RandomSource.create(), state.getSeed(at),
                OverlayTexture.NO_OVERLAY);
            ps.popPose();
            Iris.untag(raw);
            return;
        }
        if (m.quads.isEmpty()) {
            blocks.renderSingleBlock(state, ps, out, light, OverlayTexture.NO_OVERLAY);
            used.add(ItemBlockRenderTypes.getRenderType(state, false));
            return;
        }
        Matrix4f mat = ps.last().pose();
        VertexConsumer vc = buffer(CUTOUT);
        for (BakedQuad q : m.quads) {
            int ti = q.getTintIndex();
            int color = ti >= 0 && ti < m.tints.length ? m.tints[ti] : -1;
            int[] data = q.getVertices();
            int stride = data.length / 4;
            for (int v = 0; v < 4; v++) {
                int o = v * stride;
                mat.transformPosition(Float.intBitsToFloat(data[o]), Float.intBitsToFloat(data[o + 1]), Float.intBitsToFloat(data[o + 2]), V);
                vc.addVertex(V.x, V.y, V.z, color, Float.intBitsToFloat(data[o + 4]), Float.intBitsToFloat(data[o + 5]), OverlayTexture.NO_OVERLAY, light, 0f, 1f, 0f);
            }
        }
    }
    *///?}
}

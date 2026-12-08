package dev.rawrland.constructionsite.client;

import com.simibubi.create.CreateClient;
import dev.rawrland.constructionsite.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * The block model of a copycat hook or Operator Console (add-copycat-tools). Its brass parts carry the
 * texture of Create's empty copycat; with a look, those faces show the copied block's texture instead, the
 * same part of it. Everything else in the model stays.
 */
public final class CopycatPartsModel extends BakedModelWrapper<BakedModel> {

    /** The copied block, from the block entity; null without a look. */
    public static final ModelProperty<BlockState> LOOK = new ModelProperty<>();

    private static final ResourceLocation EMPTY_COPYCAT = ResourceLocation.fromNamespaceAndPath("create", "block/copycat_base");

    /** The way the model is drawn before the block state turns it. */
    private final Direction drawnFacing;

    private CopycatPartsModel(BakedModel model, Direction drawnFacing) {
        super(model);
        this.drawnFacing = drawnFacing;
    }

    /** Called from the client entry point, before models are baked. */
    public static void register() {
        register(ModBlocks.AUTO_HOOKS.copycat().getId(), Direction.EAST);
        register(ModBlocks.CRANE_HOOKS.copycat().getId(), Direction.EAST);
        register(ModBlocks.OPERATOR_CONSOLES.copycat().getId(), Direction.NORTH);
    }

    private static void register(ResourceLocation block, Direction drawnFacing) {
        CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(block, model -> new CopycatPartsModel(model, drawnFacing));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData data, @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        BlockState copied = data.get(LOOK);
        if (copied == null || state == null) {
            return quads;
        }
        CopiedLook look = CopiedLook.of(copied);
        List<BakedQuad> shown = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            shown.add(quad.getSprite().contents().name().equals(EMPTY_COPYCAT)
                ? copied(quad, look.side(onTool(state, quad.getDirection()))) : quad);
        }
        return shown;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState copied = data.get(LOOK);
        return copied == null ? super.getParticleIcon(data) : CopiedLook.of(copied).side(Direction.UP).sprite();
    }

    /** A direction in the world as the tool's own, so a look turns with its tool. */
    private Direction onTool(BlockState state, Direction direction) {
        if (direction.getAxis().isVertical()) {
            return direction;
        }
        int turned = state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue() - drawnFacing.get2DDataValue();
        return Direction.from2DDataValue(direction.get2DDataValue() - turned & 3);
    }

    /** The same face with the copied block's texture, at the same place in the texture, and its tint. */
    private static BakedQuad copied(BakedQuad quad, CopiedLook.Side side) {
        TextureAtlasSprite from = quad.getSprite();
        TextureAtlasSprite to = side.sprite();
        int[] vertices = quad.getVertices().clone();
        int size = vertices.length / 4;
        int[] tint = side.tint();
        for (int i = 0; i < 4; i++) {
            // Minecraft's block vertex format: place 0 to 2, colour 3 (alpha, blue, green, red), u and v 4 and 5.
            float u = (Float.intBitsToFloat(vertices[i * size + 4]) - from.getU0()) / (from.getU1() - from.getU0());
            float v = (Float.intBitsToFloat(vertices[i * size + 5]) - from.getV0()) / (from.getV1() - from.getV0());
            float newU = side.turned() ? v : u;
            float newV = side.turned() ? 1 - u : v;
            vertices[i * size + 3] = 0xFF000000 | tint[2] << 16 | tint[1] << 8 | tint[0];
            vertices[i * size + 4] = Float.floatToRawIntBits(to.getU0() + newU * (to.getU1() - to.getU0()));
            vertices[i * size + 5] = Float.floatToRawIntBits(to.getV0() + newV * (to.getV1() - to.getV0()));
        }
        return new BakedQuad(vertices, -1, quad.getDirection(), to, quad.isShade());
    }
}

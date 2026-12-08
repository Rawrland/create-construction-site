package dev.rawrland.constructionsite.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The textures of a block a copycat tool looks like (add-copycat-tools): one per side, taken from the
 * block's own model, with its tint (grass, leaves). The sides are the tool's own, as if the tool faced
 * north, so a look turns with its tool. Only used while drawing.
 */
final class CopiedLook {

    /**
     * One side: its texture, its tint as {red, green, blue}, whether the texture lies on its side (a lying
     * log), and its connected textures (Create's casings; null if the block has none).
     */
    record Side(TextureAtlasSprite sprite, int[] tint, boolean turned, @Nullable ConnectedLook connected) {
    }

    static final int[] WHITE = {255, 255, 255};

    private static final Map<BlockState, CopiedLook> CACHE = new HashMap<>();

    private final BakedModel model;
    private final Side[] sides = new Side[6];

    private CopiedLook(BlockState state, BakedModel model) {
        this.model = model;
        for (Direction direction : Direction.values()) {
            sides[direction.get3DDataValue()] = side(state, model, direction);
        }
    }

    /** The look of a block. Worked out once, and again after a resource reload (the model is then a new one). */
    static CopiedLook of(BlockState state) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        CopiedLook look = CACHE.get(state);
        if (look == null || look.model != model) {
            look = new CopiedLook(state, model);
            CACHE.put(state, look);
        }
        return look;
    }

    /** The side for a tool's face: along axis 0 (x), 1 (y) or 2 (z), looking toward facing (+1 or -1). See ToolPainter. */
    Side side(int axis, int facing) {
        Direction direction = switch (axis) {
            case 0 -> facing > 0 ? Direction.EAST : Direction.WEST;
            case 1 -> facing > 0 ? Direction.UP : Direction.DOWN;
            default -> facing > 0 ? Direction.SOUTH : Direction.NORTH;
        };
        return side(direction);
    }

    /** The side a tool facing north has in this direction. */
    Side side(Direction direction) {
        return sides[direction.get3DDataValue()];
    }

    private static Side side(BlockState state, BakedModel model, Direction direction) {
        // Logs, pillars: the texture's "up" runs along the block's axis. On a tool's face, up is y (or z on
        // a level face); where the axis runs across the face instead, the texture is laid on its side.
        Direction.Axis across = direction.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        boolean turned = state.hasProperty(BlockStateProperties.AXIS)
            && state.getValue(BlockStateProperties.AXIS) == across;

        List<BakedQuad> quads = model.getQuads(state, direction, RandomSource.create(42L), ModelData.EMPTY, null);
        if (quads.isEmpty()) {
            return new Side(model.getParticleIcon(ModelData.EMPTY), WHITE, turned, null);
        }
        BakedQuad quad = quads.get(0);
        int[] tint = WHITE;
        if (quad.isTinted()) {
            // Without a place: the usual green, the same everywhere, so it does not change as a vehicle drives.
            int colour = Minecraft.getInstance().getBlockColors().getColor(state, null, null, quad.getTintIndex());
            tint = new int[] {colour >> 16 & 255, colour >> 8 & 255, colour & 255};
        }
        return new Side(quad.getSprite(), tint, turned, turned ? null : ConnectedLook.of(state, model, direction, quad));
    }
}

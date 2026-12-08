package dev.rawrland.constructionsite.client;

import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The connected textures of one side of a copied block, such as Create's casings (owner, 7 December 2026).
 * The block's own model is asked what it would show among neighbours of its kind, in a pretend world that
 * holds nothing else, so every way of connecting works that only looks at the blocks around. A tile is the
 * piece of the texture atlas for one set of neighbours. PlatedSurface puts them together.
 */
final class ConnectedLook {

    // The neighbours that connect, as seen on the texture.
    static final int LEFT = 1;
    static final int RIGHT = 2;
    static final int BOTTOM = 4;
    static final int TOP = 8;
    static final int BOTTOM_LEFT = 16;
    static final int BOTTOM_RIGHT = 32;
    static final int TOP_LEFT = 64;
    static final int TOP_RIGHT = 128;
    static final int ALL = 255;

    private final BlockState state;
    private final BakedModel model;
    private final Direction side;
    /** Where the texture's right and top point on the block. */
    private final Direction right;
    private final Direction top;
    /** The tiles found so far, by neighbours: {u left, u right, v top, v bottom}. */
    private final float[][] tiles = new float[ALL + 1][];

    private ConnectedLook(BlockState state, BakedModel model, Direction side, Direction right, Direction top) {
        this.state = state;
        this.model = model;
        this.side = side;
        this.right = right;
        this.top = top;
    }

    /** The connected textures of a side, or null if the block has none there. */
    @Nullable
    static ConnectedLook of(BlockState state, BakedModel model, Direction side, BakedQuad plain) {
        Direction right = textureDirection(plain, true);
        Direction top = textureDirection(plain, false).getOpposite();
        if (right.getAxis() == side.getAxis() || top.getAxis() == side.getAxis() || right.getAxis() == top.getAxis()) {
            return null;
        }
        ConnectedLook look = new ConnectedLook(state, model, side, right, top);
        try {
            return Arrays.equals(look.tile(0), look.tile(ALL)) ? null : look;
        } catch (RuntimeException e) {
            // A model that needs the real world to connect: then it is simply shown unconnected.
            return null;
        }
    }

    /** The tile for the given connected neighbours (the constants above, added together). */
    float[] tile(int neighbours) {
        if (tiles[neighbours] == null) {
            ModelData data = model.getModelData(new Neighbours(neighbours), BlockPos.ZERO, state, ModelData.EMPTY);
            List<BakedQuad> quads = model.getQuads(state, side, RandomSource.create(42L), data, null);
            tiles[neighbours] = area(quads.get(0));
        }
        return tiles[neighbours];
    }

    /** The part of the atlas a quad shows. */
    private static float[] area(BakedQuad quad) {
        float[] area = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < 4; i++) {
            float u = value(quad, i, 4);
            float v = value(quad, i, 5);
            area[0] = Math.min(area[0], u);
            area[1] = Math.max(area[1], u);
            area[2] = Math.min(area[2], v);
            area[3] = Math.max(area[3], v);
        }
        return area;
    }

    /** The direction on the block in which the texture's u (or v) grows. */
    private static Direction textureDirection(BakedQuad quad, boolean alongU) {
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            float du = value(quad, next, 4) - value(quad, i, 4);
            float dv = value(quad, next, 5) - value(quad, i, 5);
            float grows = alongU ? du : dv;
            if (Math.abs(grows) > Math.abs(alongU ? dv : du)) {
                float sign = Math.signum(grows);
                return Direction.getNearest(
                    sign * (value(quad, next, 0) - value(quad, i, 0)),
                    sign * (value(quad, next, 1) - value(quad, i, 1)),
                    sign * (value(quad, next, 2) - value(quad, i, 2)));
            }
        }
        return quad.getDirection();
    }

    /** One number of a quad's corner: 0 to 2 the place, 4 and 5 the texture's u and v (Minecraft's block vertex format). */
    private static float value(BakedQuad quad, int corner, int index) {
        int[] vertices = quad.getVertices();
        return Float.intBitsToFloat(vertices[corner * (vertices.length / 4) + index]);
    }

    /** The pretend world: the block at zero, the same block at each connected neighbour, air everywhere else. */
    private final class Neighbours implements BlockAndTintGetter {

        private final int connected;

        private Neighbours(int connected) {
            this.connected = connected;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (along(pos, side) != 0) {
                return Blocks.AIR.defaultBlockState();
            }
            int x = along(pos, right);
            int y = along(pos, top);
            if (x == 0 && y == 0) {
                return state;
            }
            if (Math.abs(x) > 1 || Math.abs(y) > 1) {
                return Blocks.AIR.defaultBlockState();
            }
            int neighbour = y == 0 ? (x < 0 ? LEFT : RIGHT)
                : y < 0 ? (x == 0 ? BOTTOM : x < 0 ? BOTTOM_LEFT : BOTTOM_RIGHT)
                : (x == 0 ? TOP : x < 0 ? TOP_LEFT : TOP_RIGHT);
            return (connected & neighbour) != 0 ? state : Blocks.AIR.defaultBlockState();
        }

        private static int along(BlockPos pos, Direction direction) {
            return pos.getX() * direction.getStepX() + pos.getY() * direction.getStepY() + pos.getZ() * direction.getStepZ();
        }

        @Override
        @Nullable
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return 1.0F;
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return Minecraft.getInstance().level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return -1;
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }
}

package dev.rawrland.constructionsite.content.hook;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The hook's two channel slots (owner, 28 November 2026: one cheek carries the warning badge, the
 * other the two channel items). They sit in the recess of the cheek to the left of the way the
 * hook faces (the north cheek of a hook facing east; generate_hook_resources.py, hook_block()),
 * side by side. Right-clicking a slot with an item sets that half of the channel, as on a Redstone
 * Link, and the items are drawn there (Create's LinkBehaviour and LinkRenderer), on a red and a
 * blue pad as on a Redstone Link (texture auto_hook_link_panel).
 *
 * Positions in pixels for a hook facing south (the recess then faces east, x 16), turned to the
 * hook's facing. The first slot (red pad, as on Create's Redstone Link, checked in game) is the
 * one nearer the hook's front (the left one, seen from the recess).
 */
public class HookLinkSlot extends ValueBoxTransform.Dual {

    /** Just in front of the recess floor (at 13, the cheek's face at 14). */
    private static final double OUT = 13.3;
    /** The middle of the recess (y 10..15; the cheek was lowered by a pixel on 28 November 2026). */
    private static final double HEIGHT = 12.5;
    /** The slots' middles along the cheek: nearer the front, and nearer the back. */
    private static final double FRONT = 11.5;
    private static final double BACK = 4.5;

    public HookLinkSlot(boolean first) {
        super(first);
    }

    @Override
    public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
        return rotateHorizontally(state, VecHelper.voxelSpace(OUT, HEIGHT, isFirst() ? FRONT : BACK));
    }

    /** Turns the item to lie flat on the recess, facing out of it. */
    @Override
    public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack ms) {
        Direction side = state.getValue(AutoHookBlock.FACING).getCounterClockWise();
        TransformStack.of(ms).rotateYDegrees(AngleHelper.horizontalAngle(side) + 180);
    }

    /** Half the size of a pad (5 pixels square) plus a quarter pixel, in blocks: the pads are 2 pixels apart. */
    private static final double HALF_PAD = 2.75 / 16.0;

    /**
     * A click counts for this slot anywhere on its coloured pad (owner, 28 November 2026: the box
     * where the item can be switched as big as the pad), not only near the item's middle as
     * Create's default.
     */
    @Override
    public boolean testHit(LevelAccessor level, BlockPos pos, BlockState state, Vec3 localHit) {
        Vec3 middle = getLocalOffset(level, pos, state);
        return Math.abs(localHit.x - middle.x) <= HALF_PAD
            && Math.abs(localHit.y - middle.y) <= HALF_PAD
            && Math.abs(localHit.z - middle.z) <= HALF_PAD;
    }

    /** Small enough that both items fit the 5-pixel-high recess side by side. */
    @Override
    public float getScale() {
        return 0.3F;
    }
}

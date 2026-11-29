package dev.rawrland.constructionsite.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.redstone.link.LinkRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.hook.AutoHookBlock;
import dev.rawrland.constructionsite.content.hook.AutoHookBlockEntity;
import dev.rawrland.constructionsite.content.hook.LiftingEyeBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.UUID;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * Draws the Crane Hook's hook part (owner, 28 November 2026: "the bottom part of the hook turns
 * with the eye hole", around one axis). The brass block and the swivel collar are the block model;
 * the J-hook and its latch under the collar are a separate model drawn here, turned about the
 * vertical through the block's middle so the hook's bar always runs through the held ring's
 * opening, as a real swivel hook turns with its load.
 *
 * The angle comes from where the eye's body is drawn this frame, taken into the hook's own
 * coordinates: the ring's opening axis, flattened onto the level the hook hangs level in. A ring
 * looks the same turned half way round, so of the two angles that fit, the one nearer the last
 * drawn angle is taken: the hook turns smoothly and never jumps. While nothing is held the hook
 * part stays where it was last turned (it swivels freely); it starts facing the way it was placed.
 * The Release Hook's bolt is all block model. For both hooks this also draws the two items of
 * the hook's channel in the recess of its cheek, as Create draws them on a Redstone Link, and,
 * while a rope is tied on, the rope knot round the bar in the top's dent (as Simulated's Rope
 * Connector shows its knot only in use).
 *
 */
public class CraneHookRenderer implements BlockEntityRenderer<AutoHookBlockEntity> {

    public static final PartialModel SWIVEL = PartialModel.of(model("block/crane_hook_swivel"));
    public static final PartialModel SWIVEL_LATCHED = PartialModel.of(model("block/crane_hook_swivel_latched"));
    /** The rope knot on the bar in the top, drawn facing east like the block (generate_hook_resources.py). */
    public static final PartialModel ROPE_KNOT = PartialModel.of(model("block/hook_rope_knot"));

    /** An opening axis closer to straight up than this (its flat length) gives no clear angle: keep the last one. */
    private static final double MIN_FLAT = 0.2;

    public CraneHookRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Loads this class early, so the two hook models are made known before the game loads models. */
    public static void init() {
    }

    private static ResourceLocation model(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, path);
    }

    @Override
    public void render(AutoHookBlockEntity hook, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int light, int overlay) {
        // Both hooks: the two items of the hook's channel, in the recess of its cheek.
        LinkRenderer.renderOnBlockEntity(hook, partialTick, poseStack, buffers, light, overlay);
        BlockState state = hook.getBlockState();
        if (!(state.getBlock() instanceof AutoHookBlock block)) {
            return;
        }
        // Both hooks: the rope knot while a rope is tied on. The knot is the same turned half way
        // round, so only facing north or south (the bar then runs east-west) turns it.
        if (hook.showsRopeKnot()) {
            SuperByteBuffer knot = CachedBuffers.partial(ROPE_KNOT, state);
            if (state.getValue(AutoHookBlock.FACING).getAxis() == Direction.Axis.Z) {
                knot.rotateCentered((float) (Math.PI / 2), Direction.UP);
            }
            knot.light(light).renderInto(poseStack, buffers.getBuffer(RenderType.solid()));
        }
        if (block.isHinged()) {
            return;
        }
        float angle = hook.drawnSwivel;
        if (Float.isNaN(angle)) {
            angle = flatAngle(Vec3.atLowerCornerOf(state.getValue(AutoHookBlock.FACING).getNormal()));
        }
        float held = hook.holdsEye() ? heldAngle(hook, partialTick) : Float.NaN;
        if (!Float.isNaN(held)) {
            angle = nearest(held, angle);
        }
        hook.drawnSwivel = angle;

        boolean latched = state.getValue(AutoHookBlock.LATCHED);
        SuperByteBuffer part = CachedBuffers.partial(latched ? SWIVEL_LATCHED : SWIVEL, state);
        part.translate(0.5F, 0.0F, 0.5F)
            .rotateY(angle)
            .translate(-0.5F, 0.0F, -0.5F)
            .light(light)
            .renderInto(poseStack, buffers.getBuffer(RenderType.solid()));
    }

    /**
     * The angle (about the hook's vertical) that turns the hook's bar, drawn along +x, into line
     * with the held ring's opening this frame; NaN if the eye cannot be found or its opening points
     * nearly straight up or down.
     */
    private static float heldAngle(AutoHookBlockEntity hook, float partialTick) {
        Level level = hook.getLevel();
        UUID bodyId = hook.heldBody();
        BlockPos eyePos = hook.heldBlock();
        if (level == null || bodyId == null || eyePos == null) {
            return Float.NaN;
        }
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        SubLevel eyeBody = container != null ? container.getSubLevel(bodyId) : null;
        if (!(eyeBody instanceof ClientSubLevel eyeClient) || eyeBody.isRemoved()) {
            return Float.NaN;
        }
        BlockState eyeState = level.getBlockState(eyePos);
        if (!(eyeState.getBlock() instanceof LiftingEyeBlock)) {
            return Float.NaN;
        }
        Vec3 opening = LiftingEyeBlock.openingAxis(eyeState);
        Vector3d dir = new Vector3d(opening.x, opening.y, opening.z);
        eyeClient.renderPose(partialTick).orientation().transform(dir);
        if (Sable.HELPER.getContaining(hook) instanceof ClientSubLevel own) {
            own.renderPose(partialTick).orientation().transformInverse(dir);
        }
        if (Math.hypot(dir.x, dir.z) < MIN_FLAT) {
            return Float.NaN;
        }
        return flatAngle(new Vec3(dir.x, 0, dir.z));
    }

    /** The turn about +y (as rotateY turns) that takes +x to this flat direction. */
    private static float flatAngle(Vec3 dir) {
        return (float) Math.atan2(-dir.z, dir.x);
    }

    /** Of a and a + half a turn (and whole turns more or less), the one closest to last. */
    private static float nearest(float a, float last) {
        double best = a;
        double bestGap = Double.MAX_VALUE;
        for (int half = -3; half <= 3; half++) {
            double candidate = a + half * Math.PI;
            double gap = Math.abs(candidate - last);
            if (gap < bestGap) {
                bestGap = gap;
                best = candidate;
            }
        }
        // Keep the stored angle small, so it does not grow without end while the load spins.
        return (float) Math.IEEEremainder(best, 2 * Math.PI);
    }
}

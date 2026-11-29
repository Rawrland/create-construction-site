package dev.rawrland.constructionsite.content.boom;

import dev.rawrland.constructionsite.registry.ModBlocks;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * The boom's moving section as its own Create Aeronautics physics body (rework-boom-physics, first
 * test, 29 November 2026; owner: "make it working with physics object"). Used while the boom is on a
 * physics body itself (a vehicle); a boom in the normal world still moves its section as a Create
 * contraption.
 *
 * The section is a new body made of the boom's (invisible) extension blocks, as long as the boom,
 * in each of its columns; the boom still draws it. It is held to the boom's body by a joint that
 * locks every axis, and the joint's point on the boom is moved out along the boom by the boom's
 * offset every tick: the section slides out and in with it. Contacts between the two bodies are off
 * (the section slides inside the boom). Blocks placed on the section's tip are part of the section's
 * body, so Create Aeronautics' rope blocks work there: nothing is ever lifted out of the world.
 *
 * In the section's plot, the tip block of column 0 is the plot's centre block; the other blocks of
 * that column lie behind it (against the boom's facing), the other columns beside it as on the boom.
 */
final class BoomSectionBody {

    private BoomSectionBody() {
    }

    /** The boom's own body, or null if it is in the normal world. */
    @Nullable
    static ServerSubLevel ownBody(TelescopicBoomBlockEntity boom) {
        return Sable.HELPER.getContaining(boom) instanceof ServerSubLevel own ? own : null;
    }

    @Nullable
    static ServerSubLevel body(ServerLevel level, @Nullable UUID id) {
        if (id == null) {
            return null;
        }
        SubLevel body = SubLevelContainer.getContainer(level).getSubLevel(id);
        return body instanceof ServerSubLevel server && !server.isRemoved() ? server : null;
    }

    /**
     * Makes the section's body for this boom, laid out in its plot and placed where the section is
     * when the boom is out by offset. Returns the body; its centre block is column 0's tip.
     */
    static ServerSubLevel create(ServerLevel level, ServerSubLevel own, BoomGroup.Boom group, float offset, int shaftCorner,
                                 int sections, BlockPos boomPos) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        ServerSubLevel body = (ServerSubLevel) container.allocateNewSubLevel(new Pose3d());
        LevelPlot plot = body.getPlot();
        BlockPos tip = plot.getCenterBlock();
        Direction facing = group.facing();
        int across = group.size() >= 2 ? 16 : sections < 3 ? 14 : 12;
        Set<ChunkPos> made = new HashSet<>();
        for (int corner = 0; corner < group.corners(); corner++) {
            BlockPos columnTip = BoomGroup.corner(tip, facing, corner);
            for (int back = 0; back < group.length(); back++) {
                BlockPos at = columnTip.relative(facing, -back);
                ChunkPos chunk = new ChunkPos(at);
                // getChunk takes the plot's own chunk numbers, newEmptyChunk the world's (as Sable's assembly does).
                if (made.add(chunk) && plot.getChunk(plot.toLocal(chunk)) == null) {
                    plot.newEmptyChunk(chunk);
                }
                BlockState state = ModBlocks.BOOM_EXTENSION.get().defaultBlockState()
                    .setValue(BoomExtensionBlock.FACING, facing).setValue(BoomExtensionBlock.SIZE, across)
                    .setValue(BoomExtensionBlock.SHAFT, group.size() < 2 || corner == shaftCorner);
                level.setBlock(at, state, Block.UPDATE_ALL);
                if (level.getBlockEntity(at) instanceof BoomExtensionBlockEntity extension) {
                    extension.setBoom(boomPos);
                }
            }
        }

        // Where it stands: a point of the section's plot is a point of the boom's plot, moved from
        // the section's tip block to the boom's front block and out by the offset; then into the world.
        Pose3d pose = body.logicalPose();
        MassData mass = body.getMassTracker();
        Vector3dc centre = mass != null ? mass.getCenterOfMass() : null;
        Vector3d rotationPoint = centre != null ? new Vector3d(centre) : new Vector3d(tip.getX() + 0.5, tip.getY() + 0.5, tip.getZ() + 0.5);
        Vec3 inBoom = Vec3.atLowerCornerOf(group.anchor().subtract(tip))
            .add(rotationPoint.x, rotationPoint.y, rotationPoint.z)
            .add(Vec3.atLowerCornerOf(facing.getNormal()).scale(offset));
        Vec3 world = own.logicalPose().transformPosition(inBoom);
        pose.rotationPoint().set(rotationPoint);
        pose.position().set(world.x, world.y, world.z);
        pose.orientation().set(own.logicalPose().orientation());
        PhysicsPipeline pipeline = container.physicsSystem().getPipeline();
        pipeline.teleport(body, pose.position(), pose.orientation());
        body.updateLastPose();
        return body;
    }

    /**
     * Takes the section's extension blocks away (dropping nothing). Whatever was placed on the
     * section stays in its body, which is then held by nothing and falls.
     */
    static void clear(ServerLevel level, @Nullable ServerSubLevel section, BlockPos sectionTip, Direction facing) {
        if (section == null) {
            return;
        }
        BoomExtensionBlock.clearing = true;
        try {
            for (int corner = 0; corner < 4; corner++) {
                BlockPos columnTip = BoomGroup.corner(sectionTip, facing, corner);
                for (int back = 0; back <= BoomGroup.MAX_LENGTH_LARGE && !section.isRemoved(); back++) {
                    BlockPos at = columnTip.relative(facing, -back);
                    if (level.getBlockState(at).getBlock() instanceof BoomExtensionBlock) {
                        level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        } finally {
            BoomExtensionBlock.clearing = false;
        }
        // With nothing else on it, Sable removes the emptied body at once (owner, 29 November 2026: crash).
        if (!section.isRemoved()) {
            SubLevelContainer.getContainer(level).physicsSystem().getPipeline().wakeUp(section);
        }
    }

    /**
     * Tells every extension block of the section which boom it belongs to (also for a section
     * made before its blocks kept that: owner, 29 November 2026, breaking them did nothing).
     */
    static void claim(ServerLevel level, BlockPos sectionTip, Direction facing, BlockPos boomPos) {
        for (int corner = 0; corner < 4; corner++) {
            BlockPos columnTip = BoomGroup.corner(sectionTip, facing, corner);
            for (int back = 0; back <= BoomGroup.MAX_LENGTH_LARGE; back++) {
                BlockPos at = columnTip.relative(facing, -back);
                if (level.getBlockEntity(at) instanceof BoomExtensionBlockEntity extension && !boomPos.equals(extension.boom())) {
                    extension.setBoom(boomPos);
                }
            }
        }
    }

    /** The joint's point on the boom: the centre of the boom's front block, moved out by the offset. */
    static Vector3d boomPoint(BoomGroup.Boom group, float offset) {
        Vec3 at = Vec3.atCenterOf(group.anchor()).add(Vec3.atLowerCornerOf(group.facing().getNormal()).scale(offset));
        return new Vector3d(at.x, at.y, at.z);
    }

    /** Joins the section to the boom: every axis locked, contacts off between the two. */
    @Nullable
    static GenericConstraintHandle join(ServerLevel level, ServerSubLevel own, ServerSubLevel section, BlockPos sectionTip,
                                        BoomGroup.Boom group, float offset) {
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        Vec3 tip = Vec3.atCenterOf(sectionTip);
        GenericConstraintHandle joint = pipeline.addConstraint(own, section, new GenericConstraintConfiguration(
            boomPoint(group, offset), new Vector3d(tip.x, tip.y, tip.z), new Quaterniond(), new Quaterniond(),
            EnumSet.allOf(ConstraintJointAxis.class)));
        if (joint != null) {
            joint.setContactsEnabled(false);
        }
        return joint;
    }

    /** Moves the joint's point on the boom to the new offset, and wakes both bodies. */
    static void slide(ServerLevel level, GenericConstraintHandle joint, ServerSubLevel own, @Nullable ServerSubLevel section,
                      BoomGroup.Boom group, float offset) {
        joint.setFrame1(boomPoint(group, offset), new Quaterniond());
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        if (!own.isRemoved()) {
            pipeline.wakeUp(own);
        }
        if (section != null && !section.isRemoved()) {
            pipeline.wakeUp(section);
        }
    }
}

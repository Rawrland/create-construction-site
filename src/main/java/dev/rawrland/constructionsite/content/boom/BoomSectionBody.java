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
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.simulated_team.simulated.content.entities.honey_glue.HoneyGlueEntity;
import dev.simulated_team.simulated.util.assembly.SimAssemblyContraption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * The boom's moving section as its own Create Aeronautics physics body (rework-boom-physics, first
 * test, 29 November 2026; owner: "make it working with physics object"). Used for every boom since
 * the same evening: on a vehicle the joint holds it to the vehicle's body, in the normal world to the
 * world itself (as Simulated's Swivel Bearing does), so both behave the same (owner: "that we get a
 * consistant behaviour for both").
 *
 * The section is a new body made of the boom's (invisible) extension blocks, as long as the boom,
 * in each of its columns; the boom still draws it. It is held to the boom's body (or the world) by a joint that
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

    /** The boom's own body, or null if it is in the normal world (the section is then joined to the world). */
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
    static ServerSubLevel create(ServerLevel level, @Nullable ServerSubLevel own, BoomGroup.Boom group, float offset, int shaftCorner,
                                 int sections, BlockPos boomPos, boolean middle, float insideLimit) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        ServerSubLevel body = (ServerSubLevel) container.allocateNewSubLevel(new Pose3d());
        LevelPlot plot = body.getPlot();
        BlockPos tip = plot.getCenterBlock();
        Direction facing = group.facing();
        // A Triple boom's middle section is 14 pixels across, its inner one 12 (2 x 2 booms: full blocks).
        int across = group.size() >= 2 ? 16 : middle || sections < 3 ? 14 : 12;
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
                    .setValue(BoomExtensionBlock.SHAFT, !middle && (group.size() < 2 || corner == shaftCorner))
                    .setValue(BoomExtensionBlock.INSIDE, isInside(offset, back, insideLimit))
                    .setValue(BoomExtensionBlock.TIP, !middle && back == 0);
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
        Vec3 world = own != null ? own.logicalPose().transformPosition(inBoom) : inBoom;
        pose.rotationPoint().set(rotationPoint);
        pose.position().set(world.x, world.y, world.z);
        if (own != null) {
            pose.orientation().set(own.logicalPose().orientation());
        } else {
            pose.orientation().identity();
        }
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

    /**
     * Takes the blocks in front of the section's tip into the section's body, with everything stuck
     * to them: attached blocks, slime and Super Glue (and Simulated's Honey Glue), as Simulated's
     * Physics Assembler gathers them; glue goes along. Done when the boom sets off, so the tip
     * carries them out and pulls them back like a Sticky Mechanical Piston (owner, 29 November 2026:
     * "the blocks up front are not converted. they should be, and consider the glue group").
     * Boom blocks are never taken. Positions in front are on the boom's side (the world, or the
     * vehicle's plot); offset is a whole number of blocks.
     */
    static void takeFront(ServerLevel level, BoomGroup.Boom group, int offset, BlockPos sectionTip) {
        takeFrontOf(level, group, group.anchor().relative(group.facing(), offset), sectionTip);
    }

    /**
     * The same for blocks in front of another tip that stands where the section's tip stands: with
     * the boom in, the boom's front face and its sections' tips are all at the same place, so a block
     * placed there may have joined any of them (owner, 30 November 2026: "a gamble to which physics
     * object they are added"). sourceTip is column 0's tip on that side, in its own coordinates.
     */
    static void takeFrontOf(ServerLevel level, BoomGroup.Boom group, BlockPos sourceTip, BlockPos sectionTip) {
        Direction facing = group.facing();
        int corners = group.corners();
        BlockPos tipOnBoom = sourceTip;
        FrontSearch search = new FrontSearch(level, group);
        Set<BlockPos> blocks = new LinkedHashSet<>();
        for (int corner = 0; corner < corners; corner++) {
            BlockPos front = BoomGroup.corner(sourceTip, facing, corner).relative(facing, 1);
            BlockState state = level.getBlockState(front);
            if (state.isAir() || search.isBoom(front) || blocks.contains(front)) {
                continue;
            }
            if (BlockMovementChecks.isBrittle(state)) {
                // A Rope Connector, for example: Simulated's search does not start from such a block.
                if (BlockMovementChecks.isBlockAttachedTowards(state, level, front, facing.getOpposite())) {
                    blocks.add(front);
                }
                continue;
            }
            try {
                search.searchMovedStructure(level, front);
            } catch (Exception e) {
                // Too big, or something that cannot move: take what is in front alone.
                dev.rawrland.constructionsite.CreateConstructionSite.LOGGER.info(
                    "[boom test] search from {} failed: {}", front, e.toString());
                blocks.add(front);
            }
        }
        blocks.addAll(search.getBlocks());
        blocks.removeIf(pos -> level.getBlockState(pos).isAir() || search.isBoom(pos));
        dev.rawrland.constructionsite.CreateConstructionSite.LOGGER.info("[boom test] takes {} blocks: {}, glue {}, honey {}",
            blocks.size(), blocks, search.getGlues().size(), search.getHoneyGlues().size());
        if (blocks.isEmpty()) {
            return;
        }
        BlockPos shift = sectionTip.subtract(tipOnBoom);
        SubLevelAssemblyHelper.AssemblyTransform transform =
            new SubLevelAssemblyHelper.AssemblyTransform(tipOnBoom, sectionTip, 0, Rotation.NONE, level);
        List<BlockPos> list = new ArrayList<>(blocks);
        SubLevelAssemblyHelper.moveBlocks(level, transform, list);
        Vec3 move = Vec3.atLowerCornerOf(shift);
        for (SuperGlueEntity glue : new ArrayList<>(search.getGlues())) {
            AABB box = glue.getBoundingBox().move(move);
            glue.remove(Entity.RemovalReason.KILLED);
            level.addFreshEntity(new SuperGlueEntity(level, box));
        }
        for (HoneyGlueEntity glue : new ArrayList<>(search.getHoneyGlues())) {
            AABB box = glue.getBoundingBox().move(move);
            glue.remove(Entity.RemovalReason.KILLED);
            HoneyGlueEntity moved = new HoneyGlueEntity(level, box);
            level.addFreshEntity(moved);
            moved.setBoundsAndSync(box);
        }
    }

    /**
     * The boom is all in: what the section carries goes back onto the boom's side (the world, or the
     * vehicle's plot), where it stands, so a retracted boom has no section body at all (owner, 30
     * November 2026: "how about when the boom is contracted we do not have physics objects yet?").
     * The next time the boom sets off, takeFront takes it into a new section again.
     * Returns false, and moves nothing, if anything on the boom's side is in the way.
     */
    static boolean dissolve(ServerLevel level, ServerSubLevel section, BlockPos sectionTip, BlockPos tipOnBoom) {
        if (section.isRemoved()) {
            return true;
        }
        dev.ryanhcode.sable.companion.math.BoundingBox3ic bounds = section.getPlot().getBoundingBox();
        if (bounds == null) {
            return true;
        }
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && !(state.getBlock() instanceof BoomExtensionBlock)) {
                        blocks.add(pos);
                    }
                }
            }
        }
        if (blocks.isEmpty()) {
            return true;
        }
        BlockPos shift = tipOnBoom.subtract(sectionTip);
        for (BlockPos pos : blocks) {
            BlockState there = level.getBlockState(pos.offset(shift));
            if (!there.isAir() && !there.canBeReplaced()) {
                return false;
            }
        }
        SubLevelAssemblyHelper.AssemblyTransform transform =
            new SubLevelAssemblyHelper.AssemblyTransform(sectionTip, tipOnBoom, 0, Rotation.NONE, level);
        AABB box = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX() + 1, bounds.maxY() + 1, bounds.maxZ() + 1);
        List<SuperGlueEntity> glues = level.getEntitiesOfClass(SuperGlueEntity.class, box.inflate(1));
        List<HoneyGlueEntity> honey = level.getEntitiesOfClass(HoneyGlueEntity.class, box.inflate(1));
        SubLevelAssemblyHelper.moveBlocks(level, transform, blocks);
        Vec3 move = Vec3.atLowerCornerOf(shift);
        for (SuperGlueEntity glue : glues) {
            AABB moved = glue.getBoundingBox().move(move);
            glue.remove(Entity.RemovalReason.KILLED);
            level.addFreshEntity(new SuperGlueEntity(level, moved));
        }
        for (HoneyGlueEntity glue : honey) {
            AABB moved = glue.getBoundingBox().move(move);
            glue.remove(Entity.RemovalReason.KILLED);
            HoneyGlueEntity entity = new HoneyGlueEntity(level, moved);
            level.addFreshEntity(entity);
            entity.setBoundsAndSync(moved);
        }
        return true;
    }

    /** Simulated's assembly search, stopping at the boom's own blocks. */
    private static final class FrontSearch extends SimAssemblyContraption {
        private final Level level;

        private final BoomGroup.Boom group;

        FrontSearch(Level level, BoomGroup.Boom group) {
            super(null, true);
            this.level = level;
            this.group = group;
        }

        /**
         * Never taken: this boom's own blocks, and section blocks. Another boom glued to what is in
         * front is taken like any other block (owner, 5 December 2026: a boom glued to the winch
         * stayed behind).
         */
        boolean isBoom(BlockPos pos) {
            Block block = level.getBlockState(pos).getBlock();
            if (block instanceof BoomExtensionBlock) {
                return true;
            }
            return isOwnBoom(level, group, pos);
        }

        @Override
        protected boolean isAnchoringBlockAt(BlockPos pos) {
            return isBoom(pos);
        }
    }

    /**
     * Whether the section's block this far back from its tip is (partly) still inside what holds it:
     * the boom (limit 0), or for a Triple boom's inner section the middle section, out by limit.
     */
    static boolean isInside(float offset, int back, float limit) {
        // Solid only with a small gap behind it, so it never touches the face it slid out of.
        return offset - back < limit + 1.05F;
    }

    /**
     * A saved body that is not loaded: true while it may still come (Sable holds it, and is now told
     * to load it). Never make a new body meanwhile, or it may take the old one's plot.
     */
    static boolean pending(ServerLevel level, UUID id) {
        dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap holding =
            SubLevelContainer.getContainer(level).getHoldingChunkMap();
        dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel held = holding.getHoldingSubLevel(id);
        if (held == null) {
            return false;
        }
        holding.snatchAndLoad(held.pointer(), id);
        return true;
    }

    /** Sets INSIDE on the section's blocks for the boom being out by offset (only where it changes). */
    static void updateInside(ServerLevel level, BlockPos sectionTip, Direction facing, float offset, float limit) {
        for (int corner = 0; corner < 4; corner++) {
            BlockPos columnTip = BoomGroup.corner(sectionTip, facing, corner);
            for (int back = 0; back <= BoomGroup.MAX_LENGTH_LARGE; back++) {
                BlockPos at = columnTip.relative(facing, -back);
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof BoomExtensionBlock) {
                    boolean inside = isInside(offset, back, limit);
                    if (state.getValue(BoomExtensionBlock.INSIDE) != inside) {
                        level.setBlock(at, state.setValue(BoomExtensionBlock.INSIDE, inside), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /**
     * How far the section's body is from where the boom wants it (blocks): behind, ahead or to the
     * side. Used to stop the boom while something holds the section up (owner, 5 December 2026: the
     * section went into a wall, got knocked sideways, and the boom slid on without it).
     */
    static double offBy(@Nullable ServerSubLevel own, ServerSubLevel section, BlockPos sectionTip, BoomGroup.Boom group,
                        float out) {
        if (section.isRemoved() || own != null && own.isRemoved()) {
            return 0;
        }
        Pose3d pose = section.logicalPose();
        Vector3dc rotationPoint = pose.rotationPoint();
        Vec3 inBoom = new Vec3(rotationPoint.x(), rotationPoint.y(), rotationPoint.z())
            .add(Vec3.atLowerCornerOf(group.anchor().subtract(sectionTip)))
            .add(Vec3.atLowerCornerOf(group.facing().getNormal()).scale(out));
        Vec3 wanted = own != null ? own.logicalPose().transformPosition(inBoom) : inBoom;
        Vector3dc at = pose.position();
        return wanted.distanceTo(new Vec3(at.x(), at.y(), at.z()));
    }

    /**
     * For a boom in the normal world: whether a world block stands where the section (and what it
     * carries) would move into, with the section's tip at whole block cell (counted from the boom's
     * front block). The joint to the world holds the section harder than the world's blocks push
     * back, so the physics alone let it slide through them (owner, 5 December 2026); this stops it
     * like the old boom and a Mechanical Piston did.
     */
    static boolean pathBlocked(ServerLevel level, ServerSubLevel section, BlockPos sectionTip, BoomGroup.Boom group, int cell) {
        if (section.isRemoved()) {
            return false;
        }
        dev.ryanhcode.sable.companion.math.BoundingBox3ic bounds = section.getPlot().getBoundingBox();
        if (bounds == null) {
            return false;
        }
        BlockPos shift = group.anchor().relative(group.facing(), cell).subtract(sectionTip);
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.getBlock() instanceof BoomExtensionBlock && state.getValue(BoomExtensionBlock.INSIDE)) {
                        continue;
                    }
                    BlockPos target = pos.offset(shift);
                    BlockState there = level.getBlockState(target);
                    if (there.isAir() || there.canBeReplaced() || there.getBlock() instanceof BoomExtensionBlock
                        || isOwnBoom(level, group, target) || there.getCollisionShape(level, target).isEmpty()) {
                        continue;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether pos is one of this boom's own blocks. */
    static boolean isOwnBoom(Level level, BoomGroup.Boom group, BlockPos pos) {
        if (!(level.getBlockState(pos).getBlock() instanceof TelescopicBoomBlock)) {
            return false;
        }
        for (int corner = 0; corner < group.corners(); corner++) {
            BlockPos front = group.front(corner);
            for (int back = 0; back < group.length(); back++) {
                if (front.relative(group.facing(), -back).equals(pos)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The joint's point on the boom: the centre of the boom's front block, moved out by the offset. */
    static Vector3d boomPoint(BoomGroup.Boom group, float offset) {
        Vec3 at = Vec3.atCenterOf(group.anchor()).add(Vec3.atLowerCornerOf(group.facing().getNormal()).scale(offset));
        return new Vector3d(at.x, at.y, at.z);
    }

    /** Joins the section to the boom: every axis locked, contacts off between the two. */
    @Nullable
    static GenericConstraintHandle join(ServerLevel level, @Nullable ServerSubLevel own, ServerSubLevel section, BlockPos sectionTip,
                                        BoomGroup.Boom group, float offset) {
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        Vec3 tip = Vec3.atCenterOf(sectionTip);
        GenericConstraintHandle joint = pipeline.addConstraint(own, section, new GenericConstraintConfiguration(
            boomPoint(group, offset), new Vector3d(tip.x, tip.y, tip.z), new Quaterniond(), new Quaterniond(),
            EnumSet.allOf(ConstraintJointAxis.class)));
        // On a vehicle the section must not collide with the vehicle (its boom). In the normal world
        // it does collide with the world: the part inside the boom has no physics collision
        // (BoomExtensionBlock.INSIDE), so it stops at world blocks like at anything else (owner,
        // 5 December 2026: a boom in the world went through world blocks).
        if (joint != null && own != null) {
            joint.setContactsEnabled(false);
        }
        return joint;
    }

    /**
     * A free joint between a Triple boom's middle and inner sections: it holds nothing, it only
     * turns off collision between the two, as the joints to the boom do for each of them. Without it
     * the inner section rubbed on the middle one where it slides out of it (owner, 5 December 2026:
     * fine "until the point where the 3rd piece comes to play").
     */
    static GenericConstraintHandle pair(ServerLevel level, ServerSubLevel middle, BlockPos middleTip, ServerSubLevel section,
                                        BlockPos sectionTip) {
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        Vec3 a = Vec3.atCenterOf(middleTip);
        Vec3 b = Vec3.atCenterOf(sectionTip);
        GenericConstraintHandle joint = pipeline.addConstraint(middle, section, new GenericConstraintConfiguration(
            new Vector3d(a.x, a.y, a.z), new Vector3d(b.x, b.y, b.z), new Quaterniond(), new Quaterniond(),
            EnumSet.noneOf(ConstraintJointAxis.class)));
        if (joint != null) {
            joint.setContactsEnabled(false);
        }
        return joint;
    }

    /** Moves the joint's point on the boom to the new offset, and wakes both bodies. */
    static void slide(ServerLevel level, GenericConstraintHandle joint, @Nullable ServerSubLevel own, @Nullable ServerSubLevel section,
                      BoomGroup.Boom group, float offset) {
        joint.setFrame1(boomPoint(group, offset), new Quaterniond());
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        if (own != null && !own.isRemoved()) {
            pipeline.wakeUp(own);
        }
        if (section != null && !section.isRemoved()) {
            pipeline.wakeUp(section);
        }
    }
}

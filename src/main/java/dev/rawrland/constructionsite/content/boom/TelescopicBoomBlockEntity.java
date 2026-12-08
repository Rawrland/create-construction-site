package dev.rawrland.constructionsite.content.boom;

import dev.rawrland.constructionsite.content.tool.CopycatLook;
import dev.rawrland.constructionsite.content.tool.CopycatTool;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.IControlContraption;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import dev.rawrland.constructionsite.registry.ModBlocks;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import dev.simulated_team.simulated.mixin_interface.create_assembly.IControlContraptionExtension;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;

/**
 * A telescopic boom block (add-telescopic-boom). Only the boom's front block (the anchor, see
 * BoomGroup) moves and draws the boom; every block may carry the pass-through shaft (it is a
 * kinetic block for that).
 *
 * It works like Create's Mechanical Piston ({@code LinearActuatorBlockEntity} and
 * {@code MechanicalPistonBlockEntity}), driven by the rotation coming in at the back face of the
 * boom's rearmost block while that block gets no redstone (owner, 11 November 2026: one shaft,
 * switched like a Clutch; with redstone the rotation passes through to the tip instead):
 * <ul>
 * <li>Turning one way, it extends; the other way, it pulls in; at the speed of a piston turned
 *     that fast. Stopped, it goes on to the next whole block and stops there.</li>
 * <li>Standing still, everything is real blocks: the boom, one extension block per block it is
 *     out (BoomExtensionBlock, like the piston's poles), and whatever it carries. So all of it can
 *     be hit, stood on and walked into, rotation passes through to the tip, and on a Create
 *     Aeronautics vehicle it is part of the vehicle.</li>
 * <li>To move, it takes its extension blocks away and turns the blocks in front of its tip into
 *     one Create contraption (TelescopeContraption), which it moves a little each tick, on the
 *     server and on the client alike.</li>
 * </ul>
 * Pulling in, it brings back the block right in front of its tip and everything stuck to it, like
 * Create's Sticky Mechanical Piston (owner, 11 November 2026); a block that cannot move stays.
 *
 * A boom 2 x 2 wide (BoomGroup) works the same, with all four columns: its front block of corner 0
 * is the anchor, and it keeps which corner's column carries the shaft (shaftCorner), setting the
 * blocks' SHAFT and THROUGH to match (syncStates).
 *
 * Every boom block keeps which boom it is part of (anchorOffset, length, size), as worked out by
 * BoomGroup.regroup when boom blocks are placed or taken away (owner, 14 November 2026).
 */
public class TelescopicBoomBlockEntity extends KineticBlockEntity implements IControlContraption, IControlContraptionExtension,
    BlockEntitySubLevelActor, CopycatTool {

    /** Fastest movement in blocks per tick, as Create's piston. */
    private static final float MAX_STEP = 0.49F;
    /** Speed used to reach the next whole block after the drive stopped, if it was slower. */
    private static final float SETTLE_STEP = 0.05F;

    /** How far the boom is out now, in blocks (0 = retracted). Whole while it stands still. */
    private float offset;
    /** Movement this tick, in blocks (+ out, - in); 0 standing still. Drawn between ticks. */
    private float lastStep;
    /** The physics section is on its way (set off from a whole block); not saved. */
    private boolean sectionMoving;
    /** The way it last moved: +1 out, -1 in. Where it settles when the drive stops. */
    private int lastDirection = 1;
    /** Something stood in the way: hold until the drive stops or turns the other way. */
    private boolean blocked;
    /** Where this block's boom's anchor is, from this block; null until worked out (BoomGroup.regroup). */
    @Nullable
    private BlockPos anchorOffset;
    /** The boom's length, as worked out. */
    private int length = 1;
    /** The boom's width, as worked out: 1 or 2. Its extension blocks are laid out by it. */
    private int size = 1;
    /** A boom block next to it was placed or taken away: work out the booms again on the next tick. */
    private boolean needsRegroup = true;
    /** The shaft's corner of the 2 x 2 boom this block was in, when its anchor was taken away (-1: none). */
    private int rememberedShaft = -1;
    /** Ticks until this block checks its boom against the blocks in the world (in case of changes it was not told about). */
    private int checkCountdown = 20;
    /** Which corner's column carries the shaft in a 2 x 2 boom (BoomGroup): 0 bottom left, seen from behind. */
    private int shaftCorner;
    /** Ticks until the blocks' SHAFT and THROUGH are checked again. */
    private int syncCountdown;
    /** While states are being set, the updates that causes do not start another round. */
    private static boolean syncing;

    /** The drive's speed last tick, to notice it starting again. */
    private float lastDriveSpeed;
    /** Stress of the drive: as a Mechanical Piston. */
    public static final float DRIVE_STRESS = 4.0F;

    @Nullable
    private AbstractContraptionEntity movedContraption;

    /**
     * The moving section is its own physics body (rework-boom-physics)
     * (BoomSectionBody), held by a joint that slides with the offset. Its id and its tip block (in
     * its plot) are saved; the joint is made again after loading.
     */
    @Nullable
    private UUID sectionBody;
    @Nullable
    private BlockPos sectionTip;
    @Nullable
    private GenericConstraintHandle sectionJoint;
    /**
     * A Triple boom's middle section, as its own body too (owner, 30 November 2026: "the middle
     * part does render, but does not have a physics object"). Joined to the boom like the inner
     * section, out by middleOut. The inner section is held to the boom as well; its part inside the
     * middle section has no physics collision (BoomExtensionBlock.INSIDE).
     */
    @Nullable
    private UUID middleBody;
    @Nullable
    private BlockPos middleTip;
    @Nullable
    private GenericConstraintHandle middleJoint;
    private int middleWait;
    /** Turns off collision between the middle and inner sections (BoomSectionBody.pair); not saved. */
    @Nullable
    private GenericConstraintHandle pairJoint;
    private int dissolveCountdown;
    /**
     * The boom is held: it wants to extend, but a section is more than HOLD_LIMIT off its place
     * (something is in the way). Synced, so the client holds too.
     */
    private boolean held;
    private static final double HOLD_LIMIT = 0.5;
    /** After loading: ticks waited for the section's body to be there before making a new one. */
    private int sectionWait;

    /**
     * A boom in a Ponder scene (its structure file sets "Ponder"). It never ticks there: the scene
     * slides it with ponderGlide, and the renderer draws the slide against Ponder's own clock (the
     * game is paused while a scene plays). In a world this is always false.
     */
    private boolean ponder;
    /** Ponder only: where the current slide started, when (Ponder's clock) and how many ticks it takes. */
    private float glideFrom;
    private long glideStart = -1;
    private int glideTicks = 1;

    public TelescopicBoomBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TELESCOPIC_BOOM.get(), pos, state);
        // Spread the checks over the ticks.
        checkCountdown = 1 + Math.floorMod(pos.hashCode(), 20);
    }

    // ------------------------------------------------------------------ reading

    public float offset() {
        return offset;
    }

    /** The section's own physics body, or null (synced to the client for drawing). */
    @Nullable
    public UUID sectionBodyId() {
        return sectionBody;
    }

    /** The section's tip block in its body's plot, or null. */
    @Nullable
    public BlockPos sectionTipPos() {
        return sectionTip;
    }

    /** A Triple boom's middle section body, or null (synced to the client for drawing). */
    @Nullable
    public UUID middleBodyId() {
        return middleBody;
    }

    /** The middle section's tip block in its body's plot, or null. */
    @Nullable
    public BlockPos middleTipPos() {
        return middleTip;
    }

    /** The offset to draw this frame, between last tick's and this tick's. */
    public float renderOffset(float partialTick) {
        return Mth.clamp(offset + lastStep * (partialTick - 1.0F), 0, range());
    }

    public int length() {
        return length;
    }

    public int size() {
        return size;
    }

    public int shaftCorner() {
        return size >= 2 ? shaftCorner : 0;
    }

    /** The boom this block is part of, as last worked out; null if not yet. */
    @Nullable
    public BoomGroup.Boom group() {
        if (anchorOffset == null || level == null || !(getBlockState().getBlock() instanceof TelescopicBoomBlock)) {
            return null;
        }
        return new BoomGroup.Boom(worldPosition.offset(anchorOffset), facing(), length, size);
    }

    // ----------------------------------------------- the copied look (copycat version)

    private final CopycatLook look = new CopycatLook();

    @Override
    public CopycatLook look() {
        return look;
    }

    @Override
    public java.util.List<? extends CopycatTool> lookMembers() {
        BoomGroup.Boom boom = group();
        java.util.List<TelescopicBoomBlockEntity> members = new java.util.ArrayList<>();
        if (boom != null) {
            for (BlockPos pos : boom.blocks()) {
                if (pos.equals(worldPosition)) {
                    members.add(this);
                } else if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TelescopicBoomBlockEntity member
                    // Only blocks that count themselves to the same boom (after a turn they may not yet).
                    && boom.equals(member.group())) {
                    members.add(member);
                }
            }
        }
        return members.isEmpty() ? java.util.List.of(this) : members;
    }

    @Override
    public int lookSize() {
        return anchorOffset == null ? 1 : length * size * size;
    }

    @Override
    public void lookChanged() {
        notifyUpdate();
    }

    /** Whether this block is the anchor of its boom. */
    boolean isOwnAnchor() {
        return anchorOffset != null && anchorOffset.equals(BlockPos.ZERO);
    }

    /** Keeps the boom this block is part of (BoomGroup.regroup). */
    void setGroup(BoomGroup.Boom boom) {
        BlockPos newOffset = boom.anchor().subtract(worldPosition);
        boolean changed = !newOffset.equals(anchorOffset) || length != boom.length() || size != boom.size();
        if (changed && isOut()) {
            // Its boom changes: pull in first, with the old layout (the regrouping does this for
            // the old anchors already; this is for anything else left out).
            collapse();
        }
        anchorOffset = newOffset;
        length = boom.length();
        size = boom.size();
        needsRegroup = false;
        if (changed) {
            notifyUpdate();
        }
    }

    void setShaftCorner(int corner) {
        if (shaftCorner != corner) {
            shaftCorner = corner;
            notifyUpdate();
        }
    }

    void markRegroup() {
        needsRegroup = true;
    }

    /** Its 2 x 2 boom's anchor is being taken away: keep the shaft's corner for the boom that is left. */
    void rememberShaft(int corner) {
        rememberedShaft = corner;
        needsRegroup = true;
    }

    /** The remembered shaft corner, once (-1 if none). */
    int takeRememberedShaft() {
        int corner = rememberedShaft;
        rememberedShaft = -1;
        return corner;
    }

    public int sections() {
        return getBlockState().getBlock() instanceof TelescopicBoomBlock block ? block.sections() : 2;
    }

    public Direction facing() {
        return getBlockState().getValue(TelescopicBoomBlock.FACING);
    }

    /** Whether rotation passes through this block's front face (see TelescopicBoomBlock.THROUGH). */
    public boolean passesThrough() {
        return getBlockState().getValue(TelescopicBoomBlock.THROUGH);
    }

    /**
     * This block drives the boom: the rearmost block of the shaft's column, without redstone. It
     * then takes the drive's stress.
     */
    public boolean isDriving() {
        return !passesThrough() && getBlockState().getValue(TelescopicBoomBlock.SHAFT)
            && getBlockState().getBlock() instanceof TelescopicBoomBlock block
            && level != null && block.isRearmost(level, worldPosition, getBlockState());
    }

    @Override
    public float calculateStressApplied() {
        float impact = isDriving() ? DRIVE_STRESS : 0;
        this.lastStressApplied = impact;
        return impact;
    }

    /** How far this boom can extend: its length for each inner section. */
    public int range() {
        return length * (sections() - 1);
    }

    // ------------------------------------------------------------------ Ponder

    /** Whether this boom stands in a Ponder scene (see ponder). */
    public boolean isPonder() {
        return ponder;
    }

    /**
     * Ponder only: slides the boom from where it is drawn now to the given offset over the given
     * ticks; now is Ponder's clock (TelescopicBoomRenderer.clock).
     */
    public void ponderGlide(float to, int ticks, long now) {
        glideFrom = ponderOffset(now, 0);
        offset = Mth.clamp(to, 0, range());
        glideStart = now;
        glideTicks = Math.max(1, ticks);
        lastStep = 0;
    }

    /** Ponder only: the offset to draw at this moment of Ponder's clock. */
    public float ponderOffset(long now, float partialTick) {
        if (glideStart < 0) {
            return offset;
        }
        float t = Mth.clamp((now - glideStart + partialTick) / glideTicks, 0, 1);
        return glideFrom + (offset - glideFrom) * t;
    }

    /** Whether the boom is out or moving. */
    public boolean isOut() {
        return offset > 0 || movedContraption != null || sectionBody != null || middleBody != null;
    }

    public boolean isAnchor() {
        return isOwnAnchor();
    }

    /**
     * How far the middle section of a triple boom is out when the boom is out this far: it goes out
     * first, then the inner one (owner, 11 November 2026).
     */
    public static float middleOut(float out, int length) {
        return Math.min(out, length);
    }

    /**
     * The speed driving this boom: the rearmost block's rotation while it drives, else 0. Signed so
     * that the same turning (seen from behind the boom) extends whichever way the boom points.
     */
    private float driveSpeed(BoomGroup.Boom boom) {
        BlockPos back = boom.rear(shaftCorner());
        if (level.getBlockEntity(back) instanceof TelescopicBoomBlockEntity rear && rear.isDriving()) {
            return rear.getSpeed() * facing().getAxisDirection().getStep();
        }
        return 0;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level == null || ponder) {
            return;
        }
        if (movedContraption != null && !movedContraption.isAlive()) {
            movedContraption = null;
        }
        boolean client = level.isClientSide;
        lastStep = 0;
        if (!client) {
            if (needsRegroup || anchorOffset == null) {
                BoomGroup.regroup(level, worldPosition);
            } else if (--checkCountdown <= 0) {
                // Now and then: is the kept boom still right? (Changes nobody told it about.) The
                // anchor checks against the blocks, the others that their anchor agrees.
                checkCountdown = 20;
                BoomGroup.Boom kept = group();
                boolean right = isOwnAnchor()
                    ? BoomGroup.find(level, worldPosition).equals(kept)
                    : kept != null && level.getBlockEntity(kept.anchor()) instanceof TelescopicBoomBlockEntity anchor
                        && anchor.isOwnAnchor() && kept.equals(anchor.group());
                if (!right) {
                    BoomGroup.regroup(level, worldPosition);
                }
            }
        }
        BoomGroup.Boom boom = group();
        if (boom == null || !boom.anchor().equals(worldPosition)) {
            // Not (or no longer) the front block.
            if (!client && isOut()) {
                collapse();
            }
            return;
        }
        if (!client && --syncCountdown <= 0) {
            syncCountdown = 10;
            syncStates(boom);
        }
        // The section moves as its own physics body everywhere, joined to the boom's body or, for a
        // boom in the normal world, to the world (owner, 29 November 2026: "normal world booms should
        // also work like we changed them for vehicles now"). A section made before (or before
        // loading) gets its joint back.
        ServerSubLevel ownBody = client ? null : BoomSectionBody.ownBody(this);
        boolean physics = !client;
        if (physics && (sectionBody != null && (sectionJoint == null || !sectionJoint.isValid())
            || middleBody != null && (middleJoint == null || !middleJoint.isValid()
                || sectionBody != null && (pairJoint == null || !pairJoint.isValid())))) {
            ensureSection((ServerLevel) level, ownBody, boom);
        }

        // The drive: speed from the rearmost block's rotation, like a piston turned that fast.
        float rpm = driveSpeed(boom);
        int direction = (int) Math.signum(rpm);
        if (direction != 0 && (direction != lastDirection || lastDriveSpeed == 0)) {
            // Started again, or turned round: try again even if something was in the way.
            blocked = false;
        }
        if (direction != 0) {
            lastDirection = direction;
        }
        lastDriveSpeed = rpm;

        float goal;
        float speed;
        if (direction > 0) {
            goal = range();
            speed = Math.min(Math.abs(KineticBlockEntity.convertToLinear(rpm)), MAX_STEP);
        } else if (direction < 0) {
            goal = 0;
            speed = Math.min(Math.abs(KineticBlockEntity.convertToLinear(rpm)), MAX_STEP);
        } else {
            // Stopped: on to the next whole block in the way it was going.
            goal = lastDirection > 0 ? Mth.ceil(offset) : Mth.floor(offset);
            speed = SETTLE_STEP;
        }
        goal = Mth.clamp(goal, 0, range());
        if (offset == goal || blocked || speed <= 0) {
            if (physics && offset == 0 && (sectionBody != null || middleBody != null) && --dissolveCountdown <= 0) {
                // Tried again now and then (something on the boom's side may have been in the way).
                dissolveCountdown = 20;
                dissolveSections(boom);
            }
            return;
        }
        // A triple boom stops in between, where its middle section is all out: from there the inner
        // section moves on its own (another contraption).
        float target = goal;
        if (sections() >= 3 && (offset < length && goal > length || offset > length && goal < length)) {
            target = length;
        }

        // On a physics body the section is its own body on a sliding joint: nothing is lifted out of
        // the world (owner, 29 November 2026: rope blocks on the tip dropped). Otherwise, setting off
        // from standing still, the moving section and what it carries become a contraption.
        if (physics) {
            if (movedContraption != null) {
                // Left moving the old way (a world saved mid-move): put it down first.
                offset = Math.round(offset);
                putDown();
            }
            if (!ensureSection((ServerLevel) level, ownBody, boom)) {
                blocked = true;
                notifyUpdate();
                return;
            }
            if (!sectionMoving) {
                // Setting off from a whole block: what is in front of the tip (and stuck to it) joins
                // the section. (Loaded in between two blocks, there is nothing lined up to take.)
                if (offset == Math.round(offset)) {
                    BoomSectionBody.takeFront((ServerLevel) level, boom, Math.round(offset), sectionTip);
                }
                sectionMoving = true;
            }
        } else if (!client && movedContraption == null && offset == Math.round(offset) && !startMoving(target > offset)) {
            blocked = true;
            notifyUpdate();
            return;
        }

        float step = Math.signum(target - offset) * Math.min(Math.abs(target - offset), speed);
        // Like a Mechanical Piston that is blocked: while a section is held up (by a wall, another
        // body, a heavy load), the boom does not extend further. It moves on once the section has
        // caught up; retracting always goes.
        if (physics && step > 0) {
            boolean nowHeld = sectionHeldUp((ServerLevel) level, ownBody, boom)
                || ownBody == null && pathBlocked((ServerLevel) level, boom, offset + step);
            if (nowHeld != held) {
                held = nowHeld;
                notifyUpdate();
            }
        } else if (!client && held) {
            held = false;
            notifyUpdate();
        }
        if (held && step > 0) {
            return;
        }
        float next = offset + step;
        if (movedContraption != null) {
            if (!client && collides(offset, next)) {
                // Something is in the way: stop at the last whole block before it, and hold there.
                offset = step > 0 ? Mth.ceil(offset) : Mth.floor(offset);
                blocked = true;
                arrive();
                return;
            }
            Vec3 motion = Vec3.atLowerCornerOf(facing().getNormal()).scale(step);
            movedContraption.setContraptionMotion(motion);
            movedContraption.move(motion.x, motion.y, motion.z);
        }
        offset = next;
        lastStep = step;
        if (physics && sectionJoint != null) {
            BoomSectionBody.slide((ServerLevel) level, sectionJoint, ownBody, BoomSectionBody.body((ServerLevel) level, sectionBody),
                boom, offset);
            BoomSectionBody.updateInside((ServerLevel) level, sectionTip, boom.facing(), offset, middleLimit());
            slideMiddle((ServerLevel) level, ownBody, boom);
        }

        // Stops only where it must: at either end, between the triple's stages, or at a whole block
        // once the drive has stopped.
        if (offset == target) {
            if (client) {
                if (movedContraption != null) {
                    movedContraption.setContraptionMotion(Vec3.ZERO);
                    Vec3 at = toPosition(offset);
                    movedContraption.setPos(at.x, at.y, at.z);
                }
            } else {
                arrive();
            }
        }
    }

    /**
     * Whether the moving blocks, going from one offset to the next, run into a solid block: checked
     * when they reach into the next cell, for every block at the front of the contraption in the
     * way it moves. The boom's own blocks and its sections that stay out do not count (the hidden
     * part of the moving section slides into them).
     */
    private boolean collides(float from, float to) {
        boolean out = to > from;
        int cell;
        if (out) {
            if (Mth.ceil(to) <= Mth.ceil(from)) {
                return false;
            }
            cell = Mth.ceil(to);
        } else {
            if (Mth.floor(to) >= Mth.floor(from)) {
                return false;
            }
            cell = Mth.floor(to);
        }
        Direction facing = facing();
        Direction way = out ? facing : facing.getOpposite();
        BoomGroup.Boom boom = group();
        var blocks = movedContraption.getContraption().getBlocks();
        for (BlockPos local : blocks.keySet()) {
            if (blocks.containsKey(local.relative(way))) {
                continue;
            }
            BlockPos at = worldPosition.offset(local).relative(facing, cell);
            BlockState state = level.getBlockState(at);
            if (state.canBeReplaced() || state.getCollisionShape(level, at).isEmpty()) {
                continue;
            }
            if (state.getBlock() instanceof TelescopicBoomBlock && boom != null && boom.contains(at)) {
                continue;
            }
            if (state.getBlock() instanceof BoomExtensionBlock && state.getValue(BoomExtensionBlock.FACING) == facing
                && inColumn(at)) {
                continue;
            }
            return true;
        }
        return false;
    }

    /** Whether a position lies on the line of one of the boom's columns. */
    private boolean inColumn(BlockPos pos) {
        Direction facing = facing();
        for (BlockPos column : columns()) {
            BlockPos diff = pos.subtract(column);
            int along = diff.getX() * facing.getStepX() + diff.getY() * facing.getStepY() + diff.getZ() * facing.getStepZ();
            if (column.relative(facing, along).equals(pos)) {
                return true;
            }
        }
        return false;
    }

    /** The front block of each of the boom's columns, as last seen (just this block for a boom 1 wide). */
    private BlockPos[] columns() {
        BlockPos[] columns = new BlockPos[size * size];
        for (int corner = 0; corner < columns.length; corner++) {
            columns[corner] = BoomGroup.corner(worldPosition, facing(), corner);
        }
        return columns;
    }

    // ------------------------------------------------------- the shaft of a 2 x 2 boom

    /** The wrench on a back block: the shaft moves to that block's column. */
    void moveShaft(BoomGroup.Boom boom, int corner) {
        shaftCorner = corner;
        // Extension blocks out in front carry the shaft along too.
        if (offset > 0 && movedContraption == null && sectionBody == null) {
            placeExtension(Math.round(offset));
        }
        syncStates(boom);
        refreshKinetics(boom);
        notifyUpdate();
    }

    /**
     * After the shaft moved to another column: every block of the boom, its extension blocks and the
     * block at each column's tip leave Create's rotation network and join it again. So no block keeps
     * the speed it had from the old column (owner, 22 November 2026: on a 2 x 2 boom the tip still
     * turned after the wrench moved the shaft while the rotation was running).
     */
    private void refreshKinetics(BoomGroup.Boom boom) {
        java.util.List<KineticBlockEntity> parts = new java.util.ArrayList<>();
        for (BlockPos pos : boom.blocks()) {
            if (level.getBlockEntity(pos) instanceof KineticBlockEntity kinetic) {
                parts.add(kinetic);
            }
        }
        int out = Math.round(offset);
        for (BlockPos column : columns()) {
            for (int ahead = 1; ahead <= out + 1; ahead++) {
                if (level.getBlockEntity(column.relative(facing(), ahead)) instanceof KineticBlockEntity kinetic
                    && !parts.contains(kinetic)) {
                    parts.add(kinetic);
                }
            }
        }
        for (KineticBlockEntity part : parts) {
            part.detachKinetics();
            part.removeSource();
        }
        for (KineticBlockEntity part : parts) {
            part.attachKinetics();
        }
    }

    /**
     * Sets SHAFT and THROUGH on all the boom's blocks: the shaft in the shaft corner's column only
     * (every block of a boom 1 wide); THROUGH everywhere except on a back block while no back
     * block gets redstone.
     */
    void syncStates(BoomGroup.Boom boom) {
        if (level == null || level.isClientSide || syncing || !boom.anchor().equals(worldPosition)) {
            return;
        }
        syncing = true;
        try {
            boolean powered = false;
            for (int corner = 0; corner < boom.corners(); corner++) {
                powered |= level.hasNeighborSignal(boom.rear(corner));
            }
            int shaft = boom.size() >= 2 ? shaftCorner : 0;
            for (int corner = 0; corner < boom.corners(); corner++) {
                for (int back = 0; back < boom.length(); back++) {
                    BlockPos at = boom.front(corner).relative(boom.facing(), -back);
                    BlockState state = level.getBlockState(at);
                    if (!(state.getBlock() instanceof TelescopicBoomBlock)) {
                        continue;
                    }
                    BlockState wanted = state
                        .setValue(TelescopicBoomBlock.SHAFT, corner == shaft)
                        .setValue(TelescopicBoomBlock.THROUGH, back < boom.length() - 1 || powered);
                    if (wanted != state) {
                        KineticBlockEntity.switchToBlockState(level, at, wanted);
                    }
                }
            }
            // A section that is its own body: its shaft in the same column (the wrench may have moved it).
            if (sectionBody != null && sectionTip != null) {
                for (int corner = 0; corner < boom.corners(); corner++) {
                    for (int back = 0; back < boom.length(); back++) {
                        BlockPos at = BoomGroup.corner(sectionTip, boom.facing(), corner).relative(boom.facing(), -back);
                        BlockState state = level.getBlockState(at);
                        if (state.getBlock() instanceof BoomExtensionBlock && state.getValue(BoomExtensionBlock.SHAFT) != (corner == shaft)) {
                            KineticBlockEntity.switchToBlockState(level, at, state.setValue(BoomExtensionBlock.SHAFT, corner == shaft));
                        }
                    }
                }
            }
        } finally {
            syncing = false;
        }
    }

    /** Where the contraption stands when the boom is out this far. */
    private Vec3 toPosition(float out) {
        return Vec3.atLowerCornerOf(worldPosition).add(Vec3.atLowerCornerOf(facing().getNormal()).scale(out));
    }

    // ------------------------------------------------------- moving, like a piston

    /**
     * Gets ready to move from standing still: the moving section (as blocks), whatever is fastened
     * to its visible part, and the blocks in front of the tip become one contraption. Going out,
     * the line in front is pushed; coming in, what is stuck to the tip comes back. False if
     * something that must move cannot (a block in the way that cannot be pushed, or something
     * fastened to the section that cannot move): then the boom stays as it was.
     */
    private boolean startMoving(boolean extending) {
        int start = Math.round(offset);
        offset = start;
        // Which section moves: on a triple boom, past its length, only the inner one.
        boolean innerOnly = sections() >= 3 && (start > length || start == length && extending);
        int firstMoving = innerOnly ? length + 1 : 1;
        int across = size >= 2 ? 16 : sections() < 3 || !innerOnly ? 14 : 12;
        TelescopeContraption contraption = new TelescopeContraption(facing(), length, start, size, !extending,
            firstMoving, across, shaftCorner());
        try {
            contraption.assemble(level, worldPosition);
        } catch (AssemblyException e) {
            return false;
        }
        BoomExtensionBlock.clearing = true;
        try {
            contraption.removeBlocksFromWorld(level, contraption.removalOffset());
        } finally {
            BoomExtensionBlock.clearing = false;
        }
        contraption.addHiddenSections();
        ControlledContraptionEntity entity = ControlledContraptionEntity.create(level, this, contraption);
        Vec3 at = toPosition(offset);
        entity.setPos(at.x, at.y, at.z);
        level.addFreshEntity(entity);
        movedContraption = entity;
        AllSoundEvents.CONTRAPTION_ASSEMBLE.playOnServer(level, worldPosition);
        notifyUpdate();
        return true;
    }

    /** Stops at a whole block: carried blocks put down, extension blocks set. */
    private void arrive() {
        offset = Math.round(offset);
        sectionMoving = false;
        if (movedContraption != null) {
            putDown();
        }
        if (sectionJoint != null && level instanceof ServerLevel serverLevel) {
            BoomSectionBody.slide(serverLevel, sectionJoint, BoomSectionBody.ownBody(this),
                BoomSectionBody.body(serverLevel, sectionBody), group(), offset);
            if (group() != null) {
                BoomSectionBody.updateInside(serverLevel, sectionTip, facing(), offset, middleLimit());
                slideMiddle(serverLevel, BoomSectionBody.ownBody(this), group());
            }
        }
        if (offset == 0 && group() != null) {
            dissolveSections(group());
        }
        notifyUpdate();
    }

    /**
     * All in: the sections' bodies go, what they carry is put back on the boom's side (see
     * BoomSectionBody.dissolve). Not while a saved section is still loading, and not if something
     * on the boom's side is in the way (then it stays as it is).
     */
    private void dissolveSections(BoomGroup.Boom boom) {
        if (!(level instanceof ServerLevel serverLevel) || sectionBody == null && middleBody == null) {
            return;
        }
        ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
        ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
        if (sectionBody != null && section == null || middleBody != null && middle == null) {
            return;
        }
        if (section != null && sectionTip != null && !BoomSectionBody.dissolve(serverLevel, section, sectionTip, boom.anchor())) {
            return;
        }
        if (middle != null && middleTip != null && !BoomSectionBody.dissolve(serverLevel, middle, middleTip, boom.anchor())) {
            return;
        }
        dropSection();
        notifyUpdate();
    }

    // ------------------------------------------------------- the section as a physics body

    /**
     * Makes sure the section's body and its joint are there. A
     * section saved with the world is waited for a few seconds after loading before a new one is
     * made. Extension blocks left in front from moving the old way are taken away first.
     */
    private boolean ensureSection(ServerLevel serverLevel, @Nullable ServerSubLevel own, BoomGroup.Boom boom) {
        if (sectionJoint != null && sectionJoint.isValid()) {
            return ensureMiddle(serverLevel, own, boom);
        }
        ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
        if (section == null && sectionBody != null) {
            // The saved section is not loaded (yet). Never make a second one meanwhile: the new one
            // could take the old one's plot, and the old one then fails to load ("Plot already
            // exists" in the log, owner, 30 November 2026). If Sable holds it, it is loaded now; it
            // is forgotten only when it is nowhere to be found for a whole minute.
            if (BoomSectionBody.pending(serverLevel, sectionBody) || ++sectionWait < 1200) {
                return false;
            }
            sectionBody = null;
            sectionTip = null;
        }
        if (section == null || sectionTip == null) {
            clearExtension(Math.round(offset));
            section = BoomSectionBody.create(serverLevel, own, boom, offset, shaftCorner(), sections(), worldPosition, false, middleLimit());
            sectionBody = section.getUniqueId();
            sectionTip = section.getPlot().getCenterBlock();
            setChanged();
        }
        sectionWait = 0;
        BoomSectionBody.claim(serverLevel, sectionTip, boom.facing(), worldPosition);
        BoomSectionBody.updateInside(serverLevel, sectionTip, boom.facing(), offset, middleLimit());
        sectionJoint = BoomSectionBody.join(serverLevel, own, section, sectionTip, boom, offset);
        return sectionJoint != null && ensureMiddle(serverLevel, own, boom);
    }

    /** A boom in the normal world: whether world blocks stand where its sections would move into. */
    private boolean pathBlocked(ServerLevel serverLevel, BoomGroup.Boom boom, float next) {
        ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
        if (section != null && sectionTip != null
            && BoomSectionBody.pathBlocked(serverLevel, section, sectionTip, boom, Mth.ceil(next))) {
            return true;
        }
        // A Triple boom's middle section moves only while the boom is not yet out by its length.
        ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
        return offset < length && middle != null && middleTip != null
            && BoomSectionBody.pathBlocked(serverLevel, middle, middleTip, boom, Mth.ceil(middleOut(next, length)));
    }

    /** Whether a section's body is more than HOLD_LIMIT off its place. */
    private boolean sectionHeldUp(ServerLevel serverLevel, @Nullable ServerSubLevel own, BoomGroup.Boom boom) {
        ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
        if (section != null && sectionTip != null
            && BoomSectionBody.offBy(own, section, sectionTip, boom, offset) > HOLD_LIMIT) {
            return true;
        }
        ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
        return middle != null && middleTip != null
            && BoomSectionBody.offBy(own, middle, middleTip, boom, middleOut(offset, length)) > HOLD_LIMIT;
    }

    /** How far a Triple boom's middle section is out (0 for a Double: the boom itself holds the section). */
    private float middleLimit() {
        return sections() >= 3 ? middleOut(offset, length) : 0;
    }

    /** A Triple boom's middle section: its body and joint, as ensureSection does for the inner one. */
    private boolean ensureMiddle(ServerLevel serverLevel, @Nullable ServerSubLevel own, BoomGroup.Boom boom) {
        if (sections() < 3) {
            return true;
        }
        if (middleJoint != null && middleJoint.isValid()) {
            return ensurePair(serverLevel);
        }
        float out = middleOut(offset, length);
        ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
        if (middle == null && middleBody != null) {
            if (BoomSectionBody.pending(serverLevel, middleBody) || ++middleWait < 1200) {
                return false;
            }
            middleBody = null;
            middleTip = null;
        }
        if (middle == null || middleTip == null) {
            middle = BoomSectionBody.create(serverLevel, own, boom, out, shaftCorner(), sections(), worldPosition, true, 0);
            middleBody = middle.getUniqueId();
            middleTip = middle.getPlot().getCenterBlock();
            setChanged();
        }
        middleWait = 0;
        BoomSectionBody.claim(serverLevel, middleTip, boom.facing(), worldPosition);
        BoomSectionBody.updateInside(serverLevel, middleTip, boom.facing(), out, 0);
        middleJoint = BoomSectionBody.join(serverLevel, own, middle, middleTip, boom, out);
        return middleJoint != null && ensurePair(serverLevel);
    }

    /** The free joint between the middle and inner sections, made again when it is gone. */
    private boolean ensurePair(ServerLevel serverLevel) {
        if (pairJoint != null && pairJoint.isValid()) {
            return true;
        }
        ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
        ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
        if (section == null || middle == null || sectionTip == null || middleTip == null) {
            return true;
        }
        pairJoint = BoomSectionBody.pair(serverLevel, middle, middleTip, section, sectionTip);
        return true;
    }

    /** Moves a Triple boom's middle section to where it is now. */
    private void slideMiddle(ServerLevel serverLevel, @Nullable ServerSubLevel own, BoomGroup.Boom boom) {
        if (middleJoint == null || !middleJoint.isValid() || middleTip == null) {
            return;
        }
        float out = middleOut(offset, length);
        BoomSectionBody.slide(serverLevel, middleJoint, own, BoomSectionBody.body(serverLevel, middleBody), boom, out);
        BoomSectionBody.updateInside(serverLevel, middleTip, boom.facing(), out, 0);
    }

    // ------------------------------------------- the shaft on to a section that is its own body

    /**
     * A section that is its own physics body is not next to the boom in the world, so the shaft
     * is passed on to it by a link, like Simulated's Swivel Bearing does with its plate (owner,
     * 29 November 2026: redstone no longer switched the boom to passing the rotation through).
     * Anchor only: the section's rearmost extension block in the shaft's column.
     */
    @Nullable
    private BlockPos sectionShaftEnd() {
        BoomGroup.Boom boom = group();
        if (sectionBody == null || sectionTip == null || boom == null) {
            return null;
        }
        int shaft = boom.size() >= 2 ? shaftCorner : 0;
        return BoomGroup.corner(sectionTip, boom.facing(), shaft).relative(boom.facing(), -(boom.length() - 1));
    }

    /** Anchor only: the front block of the shaft's column, if it passes the shaft on at its front. */
    @Nullable
    private BlockPos shaftFront() {
        BoomGroup.Boom boom = group();
        if (boom == null || level == null) {
            return null;
        }
        BlockPos front = boom.front(boom.size() >= 2 ? shaftCorner : 0);
        BlockState state = level.getBlockState(front);
        return state.getBlock() instanceof TelescopicBoomBlock && state.getValue(TelescopicBoomBlock.SHAFT)
            && state.getValue(TelescopicBoomBlock.THROUGH) ? front : null;
    }

    /** This block's link to the section's shaft, or null (not the shaft's front block, or no section). */
    @Nullable
    private BlockPos sectionLink() {
        BoomGroup.Boom boom = group();
        if (level == null || boom == null || !(level.getBlockEntity(boom.anchor()) instanceof TelescopicBoomBlockEntity anchor)) {
            return null;
        }
        if (!worldPosition.equals(anchor.shaftFront())) {
            return null;
        }
        BlockPos end = anchor.sectionShaftEnd();
        return end != null && level.getBlockState(end).getBlock() instanceof BoomExtensionBlock ? end : null;
    }

    /** Anchor only: the boom block linked to this extension block of the section, or null. */
    @Nullable
    BlockPos linkForSection(BlockPos extension) {
        return extension.equals(sectionShaftEnd()) ? shaftFront() : null;
    }

    @Override
    public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        BlockPos link = sectionLink();
        if (link != null) {
            neighbours.add(link);
        }
        return super.addPropagationLocations(block, state, neighbours);
    }

    @Override
    public boolean isCustomConnection(KineticBlockEntity other, BlockState state, BlockState otherState) {
        return other.getBlockPos().equals(sectionLink()) || super.isCustomConnection(other, state, otherState);
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState stateFrom, BlockState stateTo, BlockPos diff,
                                     boolean connectedViaAxes, boolean connectedViaCogs) {
        return target.getBlockPos().equals(sectionLink()) ? 1
            : super.propagateRotationTo(target, stateFrom, stateTo, diff, connectedViaAxes, connectedViaCogs);
    }

    /**
     * Lets go of the section's body (the boom is broken, no longer one, or the section was broken):
     * its extension blocks go, and what was placed on its tip is left as a loose body.
     */
    private void dropSection() {
        // Forgotten first: taking the blocks away must not find the section still kept here.
        GenericConstraintHandle joint = sectionJoint;
        UUID body = sectionBody;
        BlockPos tip = sectionTip;
        sectionJoint = null;
        sectionBody = null;
        sectionTip = null;
        setChanged();
        if (joint != null && joint.isValid()) {
            joint.remove();
        }
        if (level instanceof ServerLevel serverLevel && tip != null) {
            BoomSectionBody.clear(serverLevel, BoomSectionBody.body(serverLevel, body), tip, facing());
        }
        if (pairJoint != null && pairJoint.isValid()) {
            pairJoint.remove();
        }
        pairJoint = null;
        GenericConstraintHandle middleHandle = middleJoint;
        UUID middle = middleBody;
        BlockPos middleAt = middleTip;
        middleJoint = null;
        middleBody = null;
        middleTip = null;
        if (middleHandle != null && middleHandle.isValid()) {
            middleHandle.remove();
        }
        if (level instanceof ServerLevel serverLevel && middleAt != null) {
            BoomSectionBody.clear(serverLevel, BoomSectionBody.body(serverLevel, middle), middleAt, facing());
        }
    }

    @Override
    public Iterable<SubLevel> sable$getLoadingDependencies() {
        if (level instanceof ServerLevel serverLevel) {
            java.util.List<SubLevel> bodies = new java.util.ArrayList<>(2);
            ServerSubLevel section = BoomSectionBody.body(serverLevel, sectionBody);
            if (section != null) {
                bodies.add(section);
            }
            ServerSubLevel middle = BoomSectionBody.body(serverLevel, middleBody);
            if (middle != null) {
                bodies.add(middle);
            }
            return bodies;
        }
        return List.of();
    }

    @Override
    public Iterable<SubLevel> sable$getConnectionDependencies() {
        return sable$getLoadingDependencies();
    }

    /** Unloaded: the joint goes (it is made again after loading), the section is remembered. */
    @Override
    public void invalidate() {
        super.invalidate();
        if (sectionJoint != null && sectionJoint.isValid()) {
            sectionJoint.remove();
        }
        sectionJoint = null;
        if (middleJoint != null && middleJoint.isValid()) {
            middleJoint.remove();
        }
        middleJoint = null;
        if (pairJoint != null && pairJoint.isValid()) {
            pairJoint.remove();
        }
        pairJoint = null;
    }

    /**
     * Puts the moving blocks down where they are now: the section's visible part as extension
     * blocks, the rest as they were. The part of the section inside the boom is not put down.
     */
    private void putDown() {
        if (movedContraption != null && movedContraption.isAlive()) {
            Vec3 at = toPosition(Math.round(offset));
            movedContraption.setContraptionMotion(Vec3.ZERO);
            movedContraption.setPos(at.x, at.y, at.z);
            if (movedContraption.getContraption() instanceof TelescopeContraption telescope) {
                telescope.removeHiddenSections(Math.round(offset));
            }
            movedContraption.disassemble();
            AllSoundEvents.CONTRAPTION_DISASSEMBLE.playOnServer(level, worldPosition);
        }
        movedContraption = null;
    }

    /**
     * One extension block for each block the boom is out (in each column), showing the section that
     * is out there. A 2 x 2 boom's sections are almost as wide as its blocks: full blocks.
     */
    private void placeExtension(int out) {
        Direction facing = facing();
        int sections = sections();
        int middle = Math.round(middleOut(out, length));
        BlockPos[] columns = columns();
        for (int corner = 0; corner < columns.length; corner++) {
            for (int ahead = 1; ahead <= out; ahead++) {
                BlockPos at = columns[corner].relative(facing, ahead);
                BlockState there = level.getBlockState(at);
                if (!there.canBeReplaced() && !(there.getBlock() instanceof BoomExtensionBlock)) {
                    continue;
                }
                int across = size >= 2 ? 16 : sections < 3 || ahead <= middle ? 14 : 12;  // 2 pixels per section (owner)
                BlockState wanted = ModBlocks.BOOM_EXTENSION.get().defaultBlockState()
                    .setValue(BoomExtensionBlock.FACING, facing).setValue(BoomExtensionBlock.SIZE, across)
                    .setValue(BoomExtensionBlock.SHAFT, corner == shaftCorner());
                if (there.getBlock() instanceof BoomExtensionBlock) {
                    // Already there (the shaft moved): change it the way Create changes kinetic blocks.
                    if (there != wanted) {
                        KineticBlockEntity.switchToBlockState(level, at, wanted);
                    }
                } else {
                    level.setBlock(at, wanted, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** Takes this boom's extension blocks away, dropping nothing. */
    private void clearExtension(int out) {
        Direction facing = facing();
        BoomExtensionBlock.clearing = true;
        try {
            for (BlockPos column : columns()) {
                for (int ahead = 1; ahead <= Math.max(out, range()); ahead++) {
                    BlockPos at = column.relative(facing, ahead);
                    BlockState there = level.getBlockState(at);
                    if (there.getBlock() instanceof BoomExtensionBlock && there.getValue(BoomExtensionBlock.FACING) == facing) {
                        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        } finally {
            BoomExtensionBlock.clearing = false;
        }
    }

    /** An extension block was broken: the boom is in at once; what it carried stays where it is. */
    void onExtensionBroken() {
        if (level == null || level.isClientSide) {
            return;
        }
        dropSection();
        putDown();
        clearExtension(Math.round(offset));
        offset = 0;
        blocked = true;
        setChanged();
        notifyUpdate();
    }

    /** The boom is broken or no longer a boom: put everything down and take the extension away. */
    public void collapse() {
        if (level == null || level.isClientSide) {
            return;
        }
        dropSection();
        putDown();
        clearExtension(Math.max(Math.round(offset), BoomGroup.maxLength(size) * 2));
        offset = 0;
        setChanged();
        notifyUpdate();
    }

    /** Used by Simulated's Physics Assembler: put the carried blocks down before a vehicle is built. */
    public void disassemble() {
        if (level == null || level.isClientSide || movedContraption == null) {
            return;
        }
        arrive();
    }

    // ------------------------------------------------------ Create's controller hooks

    @Override
    public boolean isAttachedTo(AbstractContraptionEntity contraption) {
        return movedContraption == contraption;
    }

    @Override
    public void attach(ControlledContraptionEntity contraption) {
        movedContraption = contraption;
        if (level != null && !level.isClientSide) {
            notifyUpdate();
        }
    }

    @Override
    public void onStall() {
        if (level != null && !level.isClientSide) {
            notifyUpdate();
        }
    }

    @Override
    public boolean isValid() {
        return !isRemoved();
    }

    @Override
    public BlockPos getBlockPosition() {
        return worldPosition;
    }

    // ------------------------------------------------------------ saving and syncing

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putFloat("Offset", offset);
        tag.putInt("Direction", lastDirection);
        tag.putBoolean("Blocked", blocked);
        tag.putBoolean("Held", held);
        tag.putInt("Length", length);
        tag.putInt("Size", size);
        tag.putInt("ShaftCorner", shaftCorner);
        look.write(tag, registries);
        if (anchorOffset != null) {
            tag.putLong("AnchorOffset", anchorOffset.asLong());
        }
        if (ponder) {
            tag.putBoolean("Ponder", true);
        }
        if (sectionBody != null && sectionTip != null) {
            tag.putUUID("SectionBody", sectionBody);
            tag.put("SectionTip", NbtUtils.writeBlockPos(sectionTip));
        }
        if (middleBody != null && middleTip != null) {
            tag.putUUID("MiddleBody", middleBody);
            tag.put("MiddleTip", NbtUtils.writeBlockPos(middleTip));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        float received = tag.getFloat("Offset");
        lastDirection = tag.contains("Direction") ? tag.getInt("Direction") : 1;
        blocked = tag.getBoolean("Blocked");
        held = tag.getBoolean("Held");
        length = Math.max(1, tag.getInt("Length"));
        size = Mth.clamp(tag.getInt("Size"), 1, 2);
        shaftCorner = Mth.clamp(tag.getInt("ShaftCorner"), 0, 3);
        look.read(tag, registries);
        anchorOffset = tag.contains("AnchorOffset") ? BlockPos.of(tag.getLong("AnchorOffset")) : null;
        ponder = tag.getBoolean("Ponder");
        sectionBody = tag.hasUUID("SectionBody") ? tag.getUUID("SectionBody") : null;
        sectionTip = sectionBody != null ? NbtUtils.readBlockPos(tag, "SectionTip").orElse(null) : null;
        middleBody = tag.hasUUID("MiddleBody") ? tag.getUUID("MiddleBody") : null;
        middleTip = middleBody != null ? NbtUtils.readBlockPos(tag, "MiddleTip").orElse(null) : null;
        if (!clientPacket) {
            // Saved before booms were kept in their blocks: work it out on the first tick.
            needsRegroup = anchorOffset == null;
        }
        // The client moves along by itself; it only takes the server's offset when it has drifted
        // or when the boom stands still (a whole block).
        if (!clientPacket || blocked || Math.abs(received - offset) > 0.5F || received == Math.round(received)) {
            offset = received;
            if (clientPacket && movedContraption != null) {
                Vec3 at = toPosition(offset);
                movedContraption.setPos(at.x, at.y, at.z);
            }
        }
    }

    // ------------------------------------------------------------------ Create Aeronautics

    /**
     * Simulated's Physics Assembler asks running pistons to put their blocks down before it builds a
     * vehicle; the boom does the same, so its carried blocks become part of the vehicle.
     */
    @Override
    public void sable$disassemble() {
        disassemble();
    }
}

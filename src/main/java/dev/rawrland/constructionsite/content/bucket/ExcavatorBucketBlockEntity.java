package dev.rawrland.constructionsite.content.bucket;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.utility.CreateLang;
import com.simibubi.create.content.contraptions.Contraption;
import net.createmod.catnip.animation.AnimationTickHolder;
import dev.rawrland.constructionsite.content.material.DigCollapse;
import dev.rawrland.constructionsite.content.material.FallingMaterialEntity;
import dev.rawrland.constructionsite.content.tool.ContraptionTool;
import dev.rawrland.constructionsite.content.tool.CopycatLook;
import dev.rawrland.constructionsite.content.tool.CopycatTool;
import dev.rawrland.constructionsite.content.tool.ContraptionToolHost;
import dev.rawrland.constructionsite.content.tool.PushTracker;
import dev.rawrland.constructionsite.content.tool.TipAngle;
import dev.rawrland.constructionsite.content.tool.ToolHost;
import dev.rawrland.constructionsite.content.tool.ToolSounds;
import dev.rawrland.constructionsite.content.tool.WorldDig;
import dev.rawrland.constructionsite.content.tool.ContraptionToolShadow;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBlockEntity;
import dev.rawrland.constructionsite.compat.aeronautics.SableToolHost;

/**
 * Holds the content of one bucket block, does the digging, catches falling
 * material at its open side, and lets the content go again when the bucket is tipped.
 *
 * Every bucket block holds at most one dug block. A joined bucket is simply
 * several of these working together: its capacity is the number of its blocks.
 *
 * The work is done in {@link #work}, once per server tick, but only while this
 * block is on a contraption. That is why a bucket standing in the normal world
 * never digs and never empties. Two kinds of contraption call it:
 * <ul>
 *     <li>Create Aeronautics' simulated contraptions: Sable calls
 *     {@link #sable$tick}, which calls {@link #tickOnSimulatedContraption}.</li>
 *     <li>Create's own contraptions (bearings, pistons, minecarts, trains): there the
 *     block has no block entity of its own while it moves. A stand-in copy made
 *     from its saved data does the work (see {@link ContraptionToolShadow}).</li>
 * </ul>
 * Where the work needs to know where the bucket is in the world, it asks its
 * {@link ToolHost}, which is different for the two kinds.
 *
 * It builds on Create's SmartBlockEntity. That base class takes care of saving
 * and of sending changes to the players' games, and lets ready-made parts
 * ("behaviours") be plugged into the block entity: here Create Aeronautics' rope end.
 */
public class ExcavatorBucketBlockEntity extends SmartBlockEntity
    implements IHaveGoggleInformation, ContraptionTool, CopycatTool, RopeStrandHolderBlockEntity {

    /**
     * Distance from the block centre to the dig point, along the open side.
     * 0.5 reaches the open face, plus 2 pixels (2/16 = 0.125). Used to tell how the bucket moves.
     */
    private static final double PROBE_DISTANCE = 0.5 + 2.0 / 16.0;

    // The dig area: where the bucket looks for blocks to dig. It covers the whole
    // open face of each opening block and the teeth of the bottom row.
    // All in blocks; the distances in front grow with the bucket's size (the bigger of height and depth).

    /** Sideways and up/down positions of the sample points on the open face, from the block centre. */
    private static final double[] FACE_SAMPLES = {-0.4, 0.0, 0.4};
    /** How far in front of the open face the face samples lie, for a 1-high bucket (2 pixels). */
    private static final double FACE_REACH = 2.0 / 16.0;
    /** How far in front of the open face the teeth samples lie, for a 1-high bucket (3.5 pixels, just inside the tips). */
    private static final double TEETH_REACH = 3.5 / 16.0;
    /** Height of the teeth samples, from the block centre: just above the bottom of the block. */
    private static final double TEETH_HEIGHT = -0.45;

    // How the bucket moves is judged by a PushTracker, over a quarter of a second.

    /** Pushing: at least this share of the movement must point out of the open side. */
    private static final double PUSH_SHARE = 0.3;
    /** Scooping: at least this share of the movement must point toward the teeth edge. */
    private static final double SCOOP_SHARE = 0.5;
    /** Scooping while backing away does not count: at most this share of the movement may point backward. */
    private static final double SCOOP_MAX_BACKWARD_SHARE = 0.2;

    // Emptying: a bucket whose open side points downward lets its content go.

    // The angles (20 degrees for a full bucket, 45 for the last block) are shared with the dump body: see TipAngle.

    /**
     * The bucket counts as tipped when the downward part of its open side's
     * direction is above this: the sine of the angle for a full bucket.
     */
    private static final double TIP_LIMIT = TipAngle.FULL_LIMIT;
    /** A tipped bucket releases blocks once every this many ticks (a quarter of a second). Set by the spec. */
    private static final int RELEASE_INTERVAL_TICKS = 5;
    /** Released blocks appear this far in front of the block centre: in the middle of the next block. */
    private static final double RELEASE_DISTANCE = 1.0;
    /** How many ticks a door bucket's door takes to swing fully open or closed. */
    private static final int DOOR_SWING_TICKS = 4;
    /** The door's angle is sent to players again once the tilt has changed by this much, in degrees. As the Dump Body. */
    private static final float DOOR_ANGLE_SEND_STEP = 3.0F;

    // Catching: a bucket with room takes in falling material that reaches its open side.

    /**
     * Size of the catch zone of one opening block, in blocks: a cube of this
     * size around the middle of the open face. Falling material whose middle is
     * inside it is caught. To be tuned in game: too small and fast material
     * slips past, too large and the bucket takes what only falls past its lip.
     */
    private static final double CATCH_ZONE_SIZE = 1.0;

    private static final String GOGGLES_TITLE = "gui.goggles.create_construction_site.excavator_bucket.title";
    private static final String GOGGLES_FILL = "gui.goggles.create_construction_site.excavator_bucket.fill";
    private static final String GOGGLES_EMPTY = "gui.goggles.create_construction_site.excavator_bucket.empty";
    private static final String GOGGLES_DOOR_UNLOCKED = "gui.goggles.create_construction_site.excavator_bucket.door_unlocked";
    private static final String GOGGLES_DOOR_LOCKED = "gui.goggles.create_construction_site.excavator_bucket.door_locked";

    private static final String TAG_STORED_BLOCK = "StoredBlock";
    private static final String TAG_STORED_BLOCK_ENTITY = "StoredBlockEntity";
    private static final String TAG_HAS_CONTENT = "HasContent";
    private static final String TAG_PICKED_UP_AT = "PickedUpAt";
    private static final String TAG_ANCHOR_X = "AnchorX";
    private static final String TAG_ANCHOR_Y = "AnchorY";
    private static final String TAG_ANCHOR_Z = "AnchorZ";
    private static final String TAG_GROUP_HEIGHT = "GroupHeight";
    private static final String TAG_GROUP_DEPTH = "GroupDepth";
    private static final String TAG_GROUP_WIDTH = "GroupWidth";
    private static final String TAG_DOOR = "Door";
    private static final String TAG_DOOR_OPEN = "DoorOpen";
    private static final String TAG_DOOR_ANGLE = "DoorAngle";
    private static final String TAG_HOLD_UNTIL_LEVEL = "HoldUntilLevel";

    // ----------------------------------------------------------------- content

    /** The dug block, exactly as it was in the world. Null while this block is empty. */
    @Nullable
    private BlockState storedState;

    /** Extra data of the dug block (for example the items in a chest). Null if it had none. */
    @Nullable
    private CompoundTag storedBlockEntityData;

    /** Game time at which the content was picked up. Decides which block was "picked up last". */
    private long pickedUpAt;

    // ------------------------------------------------------------------- group

    /** Where the bucket's anchor (bottom front left block) is, counted from this block. Zero for a single bucket. */
    private BlockPos anchorOffset = BlockPos.ZERO;

    /** Height of the bucket this block belongs to, in blocks. */
    private int groupHeight = 1;

    /** Depth of the bucket this block belongs to, in blocks (owner, 12 December 2026: no longer tied to the height). */
    private int groupDepth = 1;

    /** Width of the bucket this block belongs to, in blocks. */
    private int groupWidth = 1;

    /**
     * True for a door bucket: a square box whose back is a door that opens when it is tipped back
     * while a redstone signal releases its latch.
     * A new bucket is a normal one; the wrench switches the whole bucket. All blocks of a bucket
     * hold the same value. (Replaced the mount, owner, 6 December 2026.)
     */
    private boolean door;

    /** True while a door bucket's door is open. Only the anchor block's value counts; sent to players for the drawing. */
    private boolean doorOpen;

    /** How far the bucket is tipped back while its door is open, in degrees: the door hangs plumb, so it opens by this much. */
    private float doorAngle;

    /**
     * Client only, not saved: animation time (Create's, which also runs in Ponder) at which the
     * door last started to open or close. Drives the swing.
     */
    private float doorMovedAt = -1000.0F;

    /**
     * Set when the bucket digs while tipped downward. It then keeps its content
     * until it has been brought back to level. Only the anchor block's value counts.
     */
    private boolean holdUntilLevel;

    // ------------------------------------------------------- not saved, per tick

    /** Follows this block's dig point in the world and tells how it moved over the last ticks. */
    private final PushTracker pushTracker = new PushTracker();

    /** Set after the first tick on a contraption, where joining is checked once more. */
    private boolean regroupedOnContraption;

    /** Ticks left until a tipped bucket releases its next blocks. Only used by the anchor block. */
    private int releaseCooldown;

    /**
     * The contraption this block is working on, while it works. Set for the
     * length of one tick on a simulated contraption, and for good on a stand-in
     * copy on one of Create's own contraptions. Null otherwise: then the other
     * blocks of the bucket are looked up in this block's level.
     */
    @Nullable
    private ToolHost host;

    /**
     * Set when this block was put down by one of Create's contraptions. Joining
     * is then checked again once all blocks are in place, because the contraption
     * may have turned the bucket.
     */
    private boolean regroupAfterMove;

    public ExcavatorBucketBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXCAVATOR_BUCKET.get(), pos, state);
    }

    /**
     * Runs every tick in the normal world. Its only job here: after one of Create's
     * contraptions has put the bucket down, check once which blocks belong together.
     */
    @Override
    public void tick() {
        super.tick();
        if (regroupAfterMove && level instanceof ServerLevel serverLevel) {
            regroupAfterMove = false;
            BucketGroup.regroup(serverLevel, getBlockPos());
        }
    }

    // ------------------------------------------------------------ this block

    public boolean isEmpty() {
        return storedState == null;
    }

    /** The stored block, or null while this block is empty. */
    @Nullable
    public BlockState getStoredState() {
        return storedState;
    }

    public long getPickedUpAt() {
        return pickedUpAt;
    }

    private void setContent(BlockState state, @Nullable CompoundTag blockEntityData, long gameTime) {
        storedState = state;
        storedBlockEntityData = blockEntityData;
        pickedUpAt = gameTime;
        changed();
    }

    /** Marks this block for saving and tells nearby players' games about the change. */
    private void changed() {
        notifyUpdate();
    }

    // -------------------------------------------------------- the whole bucket

    /** Called by {@link BucketGroup} when the bucket this block belongs to changes. */
    public void setGroup(BlockPos anchorOffset, int height, int depth, int width) {
        if (this.anchorOffset.equals(anchorOffset) && groupHeight == height && groupDepth == depth
            && groupWidth == width) {
            return;
        }
        this.anchorOffset = anchorOffset.immutable();
        this.groupHeight = height;
        this.groupDepth = depth;
        this.groupWidth = width;
        changed();
    }

    public boolean isJoined() {
        return getBlockState().getValue(ExcavatorBucketBlock.JOINED);
    }

    /** True for the one block of a joined bucket that draws it. Always true for a single bucket. */
    public boolean isAnchor() {
        return !isJoined() || anchorOffset.equals(BlockPos.ZERO);
    }

    public int getGroupHeight() {
        return isJoined() ? groupHeight : 1;
    }

    public int getGroupDepth() {
        return isJoined() ? groupDepth : 1;
    }

    public int getGroupWidth() {
        return isJoined() ? groupWidth : 1;
    }

    /** The bucket's size: the bigger of its height and depth. It decides the teeth and the edge. */
    public int getGroupSize() {
        return BucketGroup.size(getGroupHeight(), getGroupDepth());
    }

    /** Where the bucket's anchor block is, counted from this block. Zero for a single bucket. */
    public BlockPos getAnchorOffset() {
        return isJoined() ? anchorOffset : BlockPos.ZERO;
    }

    /** The positions of this block's slice: every block at the same place along the bucket's width. */
    public List<BlockPos> getSlicePositions() {
        return BucketGroup.slice(getBlockPos(), getBlockState(), anchorOffset, groupHeight, groupDepth);
    }

    /** True for a door bucket. The anchor's value is the one that counts for the whole bucket. */
    public boolean isDoorBucket() {
        return door;
    }

    /** Called by {@link BucketGroup} so that every block of a joined bucket has the same mode. */
    public void setDoorBucket(boolean door) {
        if (this.door == door) {
            return;
        }
        this.door = door;
        if (!door) {
            doorOpen = false;
        }
        changed();
    }

    /** Switches the whole bucket between a normal bucket and a door bucket. Returns the new mode. */
    public boolean toggleGroupDoor() {
        ExcavatorBucketBlockEntity anchor = getAnchor();
        boolean next = !(anchor != null ? anchor : this).door;
        for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
            member.door = next;
            member.doorOpen = false;
            member.changed();
        }
        return next;
    }

    // ----------------------------------------------- the copied look (copycat version)

    private final CopycatLook look = new CopycatLook();

    @Override
    public CopycatLook look() {
        return look;
    }

    @Override
    public List<? extends CopycatTool> lookMembers() {
        return getGroupMembers();
    }

    @Override
    public int lookSize() {
        return getGroupCapacity();
    }

    @Override
    public void lookChanged() {
        changed();
    }

    /** True while this bucket's door is open (asked of the anchor block). */
    public boolean isDoorOpen() {
        return door && doorOpen;
    }

    /**
     * How far the door is open for drawing, from 0 (closed) to 1 (open). The door swings over
     * {@link #DOOR_SWING_TICKS} ticks after it starts to open or close. Asked of the anchor block.
     */
    public float getDoorSwing(float partialTick) {
        if (!door || level == null) {
            return 0.0F;
        }
        float moved = (AnimationTickHolder.getRenderTime(level) - doorMovedAt) / DOOR_SWING_TICKS;
        float progress = Math.max(0.0F, Math.min(1.0F, moved));
        return doorOpen ? progress : 1.0F - progress;
    }

    /**
     * Opens or closes a door bucket's door, with the Dump Body's latch sound, and tells the
     * players. While open, the angle follows the tilt, sent again every few degrees.
     */
    private void setDoorOpen(ServerLevel serverLevel, boolean open, float angle) {
        boolean openChanged = open != doorOpen;
        boolean angleChanged = open && Math.abs(angle - doorAngle) >= DOOR_ANGLE_SEND_STEP;
        if (!openChanged && !angleChanged) {
            return;
        }
        if (openChanged) {
            Vec3 where = toWorld(getBlockPos().getCenter());
            serverLevel.playSound(null, BlockPos.containing(where),
                open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.7F);
            releaseCooldown = 0;
        }
        doorOpen = open;
        doorAngle = open ? angle : 0.0F;
        changed();
    }

    /**
     * True while the door's latch is released: a block of the bucket gets a redstone signal, from
     * any side (owner, 6 December 2026: "it should require redstone", also on Create's own contraptions).
     *
     * In a level (the normal world, a Create Aeronautics vehicle) that is the usual neighbour signal.
     * On Create's own contraptions moved blocks are out of the world, so two things count there:
     * a signal from a block moving on the same contraption next to the bucket (a block of redstone,
     * a lever as it was switched when the contraption was put together), and a signal in the world
     * next to where a bucket block is right now (a trip, for example at the spot where it dumps).
     */
    private boolean isDoorUnlatched() {
        if (host instanceof ContraptionToolHost contraptionHost) {
            Contraption contraption = contraptionHost.contraption();
            if (contraption.entity == null) {
                return false;
            }
            // Create builds this view of the contraption's own blocks from the entity's level.
            Level contraptionLevel = contraption.getContraptionWorld();
            Level world = contraption.entity.level();
            for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
                BlockPos local = member.getBlockPos();
                if (contraptionLevel != null && contraptionLevel.hasNeighborSignal(local)) {
                    return true;
                }
                BlockPos worldPos = BlockPos.containing(contraptionHost.toWorld(local.getCenter()));
                if (world.isLoaded(worldPos) && world.hasNeighborSignal(worldPos)) {
                    return true;
                }
            }
            return false;
        }
        for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
            if (member.level != null && member.level.hasNeighborSignal(member.getBlockPos())) {
                return true;
            }
        }
        return false;
    }

    /** How far the door hangs open when fully swung, in degrees: the bucket's backward tilt. Asked of the anchor block. */
    public float getDoorAngle() {
        return doorAngle;
    }


    /** The anchor block's block entity: the one block that acts for the whole bucket. This one for a single bucket. */
    @Nullable
    private ExcavatorBucketBlockEntity getAnchor() {
        if (isAnchor() || !canLookUpOthers()) {
            return this;
        }
        return bucketAt(getBlockPos().offset(anchorOffset));
    }

    /** True if the other blocks of this bucket can be looked up: on a contraption, or in a level. */
    private boolean canLookUpOthers() {
        return host != null || level != null;
    }

    /**
     * The bucket block entity at a position, in this block's own coordinates:
     * through the contraption while working on one, otherwise in this block's level.
     * Null if there is none there.
     */
    @Nullable
    private ExcavatorBucketBlockEntity bucketAt(BlockPos pos) {
        if (pos.equals(getBlockPos())) {
            return this;
        }
        if (host != null) {
            return host.blockEntityAt(pos) instanceof ExcavatorBucketBlockEntity other ? other : null;
        }
        if (level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ExcavatorBucketBlockEntity other) {
            return other;
        }
        return null;
    }

    /** How many blocks the whole bucket can hold: one per bucket block. */
    public int getGroupCapacity() {
        return getGroupHeight() * getGroupDepth() * getGroupWidth();
    }

    /** Game time of the last count of {@link #getGroupStoredCount}, and that count. */
    private long storedCountAt = Long.MIN_VALUE;
    private int storedCount;

    /**
     * How many blocks the whole bucket holds, for its hitbox. Counted at most once a game tick, as
     * Minecraft asks for hitboxes very often. Asks the anchor, which counts for all blocks.
     */
    public int getGroupStoredCount() {
        if (!isAnchor() && level != null && level.getBlockEntity(getBlockPos().offset(getAnchorOffset()))
            instanceof ExcavatorBucketBlockEntity anchor && anchor != this) {
            return anchor.getGroupStoredCount();
        }
        long now = level == null ? 0L : level.getGameTime();
        if (now != storedCountAt) {
            storedCountAt = now;
            int count = 0;
            for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
                if (member.getStoredState() != null) {
                    count++;
                }
            }
            storedCount = count;
        }
        return storedCount;
    }

    /** The block entities of all blocks of this bucket, this one included. Works on server and client. */
    public List<ExcavatorBucketBlockEntity> getGroupMembers() {
        List<ExcavatorBucketBlockEntity> members = new ArrayList<>();
        if (!canLookUpOthers()) {
            members.add(this);
            return members;
        }
        for (BlockPos pos : BucketGroup.members(getBlockPos(), getBlockState(), anchorOffset, groupHeight, groupDepth, groupWidth)) {
            ExcavatorBucketBlockEntity member = bucketAt(pos);
            if (member != null) {
                members.add(member);
            }
        }
        return members;
    }

    /** What the whole bucket holds: each kind of block with its count, most first. */
    public Map<Block, Integer> countGroupContent() {
        Map<Block, Integer> counts = new LinkedHashMap<>();
        for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
            if (member.storedState != null) {
                counts.merge(member.storedState.getBlock(), 1, Integer::sum);
            }
        }
        List<Map.Entry<Block, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> b.getValue() - a.getValue());
        Map<Block, Integer> result = new LinkedHashMap<>();
        for (Map.Entry<Block, Integer> entry : sorted) {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    /** This block if it is empty, otherwise the nearest empty block of the same bucket. Null if the bucket is full. */
    @Nullable
    private ExcavatorBucketBlockEntity findFreeMember() {
        if (isEmpty()) {
            return this;
        }
        ExcavatorBucketBlockEntity best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (ExcavatorBucketBlockEntity member : getGroupMembers()) {
            if (member.isEmpty()) {
                int distance = member.getBlockPos().distManhattan(getBlockPos());
                if (distance < bestDistance) {
                    best = member;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------- rope

    // A bucket takes one rope per block of its width. Each is tied to a ring on the
    // middle tooth of its column, at the column's "hook block": the block in the
    // front layer and bottom row, which carries that column's teeth.
    // Create Aeronautics' own rope item, physics and drawing are used; every bucket
    // block has a rope end (see the end of this class), only hook blocks use theirs.

    /** The hook block of one column of this bucket (0 = leftmost), or null if it cannot be found. */
    @Nullable
    public ExcavatorBucketBlockEntity getHookBlock(int column) {
        if (!canLookUpOthers()) {
            return null;
        }
        Direction right = BucketGroup.axes(getBlockState()).right();
        return bucketAt(getBlockPos().offset(getAnchorOffset()).relative(right, column));
    }

    /**
     * Looks for a hook block of this bucket, starting in this block's own column
     * and going outward one column at a time. Of two columns equally far away,
     * the one nearer the middle of the bucket is tried first.
     *
     * @param withRope true to find the nearest hook block that has a rope, false for the nearest free one
     * @return the hook block, or null if the bucket has none of that kind
     */
    @Nullable
    public ExcavatorBucketBlockEntity findHookBlock(boolean withRope) {
        int width = getGroupWidth();
        int own = getColumn();
        List<Integer> columns = new ArrayList<>();
        for (int column = 0; column < width; column++) {
            columns.add(column);
        }
        columns.sort(Comparator
            .<Integer>comparingInt(column -> Math.abs(column - own))
            .thenComparingInt(column -> Math.abs(2 * column + 1 - width)));
        for (int column : columns) {
            ExcavatorBucketBlockEntity hook = getHookBlock(column);
            if (hook != null && hook.hasRope() == withRope) {
                return hook;
            }
        }
        return null;
    }

    /** The positions of all blocks of this bucket, this one included. */
    public List<BlockPos> getGroupPositions() {
        return BucketGroup.members(getBlockPos(), getBlockState(), anchorOffset, groupHeight, groupDepth, groupWidth);
    }

    /** True if the given position is one of the blocks of this bucket. */
    public boolean isPartOfBucket(BlockPos pos) {
        return BucketGroup.members(getBlockPos(), getBlockState(), anchorOffset, groupHeight, groupDepth, groupWidth).contains(pos);
    }

    /** This block's place along the bucket's width: 0 for the leftmost block. */
    public int getColumn() {
        return -BucketGroup.along(getAnchorOffset(), BucketGroup.axes(getBlockState()).right());
    }

    /**
     * Where a rope tied to this block ends: at the ring on this block's middle
     * tooth. In the block's own position, not yet
     * converted to the world; Create Aeronautics does that. Asked by the rope end.
     */
    public Vec3 getAttachmentPoint(BlockPos pos, BlockState state) {
        int height = getGroupSize();
        BucketGroup.Axes axes = BucketGroup.axes(state);
        // Bucket pixels, measured from this block's own front bottom left corner.
        double x = BucketTeeth.ringX(getColumn(), getGroupWidth(), height) - getColumn() * 16.0;
        double y = BucketTeeth.ringY(height);
        double z = BucketTeeth.ringZ(height);
        return pos.getCenter()
            .add(Vec3.atLowerCornerOf(axes.right().getNormal()).scale(x / 16.0 - 0.5))
            .add(Vec3.atLowerCornerOf(axes.up().getNormal()).scale(y / 16.0 - 0.5))
            .add(Vec3.atLowerCornerOf(axes.back().getNormal()).scale(z / 16.0 - 0.5));
    }

    // ---------------------------------------------------------- Create's goggles

    /**
     * Shown when a player wearing Create's goggles looks at any block of the bucket:
     * how full the whole bucket is, and every kind of block in it with its count.
     * Unlike the short message above the hotbar, this panel has room for the full list.
     */
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        Map<Block, Integer> content = countGroupContent();
        int total = 0;
        for (int count : content.values()) {
            total += count;
        }

        CreateLang.builder()
            .add(Component.translatable(GOGGLES_TITLE))
            .style(ChatFormatting.WHITE)
            .forGoggles(tooltip);
        CreateLang.builder()
            .add(Component.translatable(GOGGLES_FILL, total, getGroupCapacity()))
            .style(ChatFormatting.GRAY)
            .forGoggles(tooltip);
        ExcavatorBucketBlockEntity anchor = getAnchor();
        if (anchor != null && anchor.isDoorBucket()) {
            // Whether a redstone signal releases the latch right now (owner: "locked" or "unlocked").
            boolean unlocked = anchor.isDoorUnlatched();
            CreateLang.builder()
                .add(Component.translatable(unlocked ? GOGGLES_DOOR_UNLOCKED : GOGGLES_DOOR_LOCKED))
                .style(unlocked ? ChatFormatting.GOLD : ChatFormatting.GRAY)
                .forGoggles(tooltip);
        }

        if (content.isEmpty()) {
            CreateLang.builder()
                .add(Component.translatable(GOGGLES_EMPTY))
                .style(ChatFormatting.DARK_GRAY)
                .forGoggles(tooltip);
            return true;
        }
        for (Map.Entry<Block, Integer> entry : content.entrySet()) {
            CreateLang.builder()
                .add(Component.literal(entry.getValue() + "x ").withStyle(ChatFormatting.GOLD))
                .add(entry.getKey().getName().withStyle(ChatFormatting.GRAY))
                .forGoggles(tooltip);
        }
        return true;
    }

    // ---------------------------------------------------------------- digging

    /**
     * One tick on a Create Aeronautics simulated contraption, called by
     * {@link #sable$tick} with the host that knows where the contraption is.
     */
    protected void tickOnSimulatedContraption(ServerLevel serverLevel, ToolHost simulatedHost) {
        // It is not known whether assembling a contraption runs the normal
        // "block placed" logic. So joining is checked once more here.
        // One block per bucket is enough to do this: the anchor, or a block that is on its own.
        if (!regroupedOnContraption) {
            regroupedOnContraption = true;
            if (isAnchor()) {
                BucketGroup.regroup(serverLevel, getBlockPos());
            }
        }

        // The physics of a simulated contraption already stops the bucket at a
        // block it cannot dig, so what blocks it is not needed here.
        host = simulatedHost;
        try {
            work(serverLevel);
        } finally {
            host = null;
        }
    }

    @Override
    public void setHost(@Nullable ToolHost host) {
        this.host = host;
    }

    /**
     * One tick of the bucket's work: emptying, catching and digging. The same on
     * both kinds of contraption; only the {@link #host} differs.
     *
     * @return a world position in the bucket's way that it may not dig or has no
     *         room for, while it is moving into material; null if nothing blocks it
     */
    @Nullable
    @Override
    public BlockPos work(ServerLevel serverLevel) {
        // Only blocks with an open side dig. The back layer of a 2-deep bucket just stores.
        if (!BucketGroup.isFrontLayer(getBlockState(), anchorOffset)) {
            return null;
        }

        // Positions of blocks on a contraption are not where the player sees
        // them. The host converts them to the world.
        Direction facing = getBlockState().getValue(ExcavatorBucketBlock.FACING);
        Vec3 localCentre = getBlockPos().getCenter();
        Vec3 localDigPoint = localCentre.add(Vec3.atLowerCornerOf(facing.getNormal()).scale(PROBE_DISTANCE));

        // A point one block toward the edge with the teeth, to learn which way that edge points in the world.
        Direction towardTeeth = BucketGroup.axes(getBlockState()).up().getOpposite();
        Vec3 localTeethPoint = localCentre.add(Vec3.atLowerCornerOf(towardTeeth.getNormal()));

        Vec3 worldCentre = toWorld(localCentre);
        Vec3 worldDigPoint = toWorld(localDigPoint);
        Vec3 worldTeethPoint = toWorld(localTeethPoint);

        // Which way the open side points in the world. Pointing clearly downward means the bucket is tipped.
        Vec3 openSideDirection = worldDigPoint.subtract(worldCentre).normalize();
        // How strongly it points downward: 0 when level, 1 when straight down (the sine of the angle).
        double downward = -openSideDirection.y;
        boolean tipped = downward > TIP_LIMIT;

        // One block empties the whole bucket: the anchor. Like a Dump Body, a door bucket empties
        // over whichever open side is low: its lip, as every bucket, or its door at the back.
        if (isAnchor()) {
            boolean throughDoor = false;
            if (door) {
                // As the Dump Body's tailgate: the door opens once the back points down far enough to
                // empty a full bucket, and hangs open by the tilt (owner, 6 December 2026).
                Vec3 worldBack = toWorld(localCentre.add(Vec3.atLowerCornerOf(facing.getOpposite().getNormal()).scale(0.5)));
                double backDownward = -worldBack.subtract(worldCentre).normalize().y;
                // A redstone signal releases the latch, as the trip on a mining shovel's dipper;
                // without one the door stays locked however the bucket is tipped (owner, 6 December 2026).
                throughDoor = backDownward >= TIP_LIMIT && isDoorUnlatched();
                setDoorOpen(serverLevel, throughDoor,
                    (float) Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, backDownward)))));
                if (throughDoor) {
                    tickDoorEmptying(serverLevel, backDownward);
                }
            }
            if (!throughDoor) {
                tickEmptying(serverLevel, tipped, downward);
            }
        }

        // A bucket that is emptying must not swallow what it just let go.
        // So it only catches while level, or while holding its load after digging tipped.
        // A door bucket must not swallow what it lets go through its door either.
        ExcavatorBucketBlockEntity anchorNow = getAnchor();
        boolean doorOpenNow = anchorNow != null && anchorNow.isDoorOpen();
        if (!doorOpenNow && (!tipped || isHoldingLoad())) {
            Vec3 localFaceCentre = localCentre.add(Vec3.atLowerCornerOf(facing.getNormal()).scale(0.5));
            catchFallingMaterial(serverLevel, toWorld(localFaceCentre));
        }

        boolean pushed = updatePush(worldDigPoint, openSideDirection,
            worldTeethPoint.subtract(worldCentre).normalize());
        if (!pushed) {
            return null;
        }

        // Dig every diggable block the dig area reaches, as long as the bucket has room.
        BlockPos blocked = null;
        for (BlockPos target : digAreaTargets(localCentre, facing)) {
            if (tryDig(serverLevel, target, tipped) && blocked == null) {
                blocked = target;
            }
        }
        return blocked;
    }

    @Override
    public boolean isBlockedBy(ServerLevel serverLevel, BlockPos pos) {
        if (!WorldDig.isObstacle(serverLevel, pos)) {
            return false;
        }
        return !WorldDig.canTake(serverLevel, pos) || findFreeMember() == null;
    }

    /** Where a point of this block, in its own coordinates, is in the world. Only while working. */
    private Vec3 toWorld(Vec3 localPoint) {
        if (host == null) {
            throw new IllegalStateException("The bucket only knows where it is while it works on a contraption");
        }
        return host.toWorld(localPoint);
    }

    // --------------------------------------------------------------- emptying

    /**
     * Runs on the anchor block every tick. While the bucket is tipped it lets
     * blocks go: one per block of its width every quarter second, the block
     * picked up last first. The emptier the bucket, the steeper it has to be tipped.
     */
    private void tickEmptying(ServerLevel serverLevel, boolean tipped, double downward) {
        if (!tipped) {
            // Back to level: a bucket that was holding its load may empty the next time it is tipped.
            releaseCooldown = 0;
            if (holdUntilLevel) {
                holdUntilLevel = false;
                setChanged();
            }
            return;
        }
        if (holdUntilLevel) {
            return;
        }
        if (releaseCooldown > 0) {
            releaseCooldown--;
            return;
        }
        releaseCooldown = RELEASE_INTERVAL_TICKS - 1;

        List<ExcavatorBucketBlockEntity> members = getGroupMembers();

        // What the bucket holds, the block picked up last first.
        List<ExcavatorBucketBlockEntity> filled = new ArrayList<>();
        for (ExcavatorBucketBlockEntity member : members) {
            if (!member.isEmpty()) {
                filled.add(member);
            }
        }
        if (filled.isEmpty()) {
            return;
        }
        filled.sort(Comparator.comparingLong(ExcavatorBucketBlockEntity::getPickedUpAt).reversed());

        // The places in the world where blocks can leave, sorted into the columns of the bucket's width.
        Direction facing = getBlockState().getValue(ExcavatorBucketBlock.FACING);
        Direction right = BucketGroup.axes(getBlockState()).right();
        Vec3 forward = Vec3.atLowerCornerOf(facing.getNormal()).scale(RELEASE_DISTANCE);
        Map<Integer, List<Vec3>> columns = new TreeMap<>();
        for (ExcavatorBucketBlockEntity member : members) {
            if (!BucketGroup.isFrontLayer(member.getBlockState(), member.anchorOffset)) {
                continue;
            }
            int column = BucketGroup.along(member.getBlockPos().subtract(getBlockPos()), right);
            Vec3 worldPoint = toWorld(member.getBlockPos().getCenter().add(forward));
            columns.computeIfAbsent(column, key -> new ArrayList<>()).add(worldPoint);
        }

        // Each column lets one block go, from its lowest place that is free.
        int capacity = getGroupCapacity();
        int next = 0;
        for (List<Vec3> points : columns.values()) {
            // Stop when the bucket is empty, or no longer tipped steeply enough for what is left in it.
            if (next >= filled.size() || !isSteepEnough(downward, filled.size() - next, capacity)) {
                break;
            }
            points.sort(Comparator.comparingDouble((Vec3 point) -> point.y));
            for (Vec3 point : points) {
                BlockPos place = BlockPos.containing(point);
                if (isFreeForRelease(serverLevel, place)) {
                    filled.get(next).releaseContent(serverLevel, place);
                    next++;
                    break;
                }
            }
        }
    }

    /**
     * Runs on the anchor of a door bucket while its door is open. It lets blocks go as a bucket
     * tipped over its lip does: one per column every quarter second, the block picked up last
     * first, the emptier the steeper. They appear behind the back face.
     */
    private void tickDoorEmptying(ServerLevel serverLevel, double downward) {
        if (releaseCooldown > 0) {
            releaseCooldown--;
            return;
        }
        releaseCooldown = RELEASE_INTERVAL_TICKS - 1;

        List<ExcavatorBucketBlockEntity> members = getGroupMembers();
        List<ExcavatorBucketBlockEntity> filled = new ArrayList<>();
        for (ExcavatorBucketBlockEntity member : members) {
            if (!member.isEmpty()) {
                filled.add(member);
            }
        }
        if (filled.isEmpty()) {
            return;
        }
        filled.sort(Comparator.comparingLong(ExcavatorBucketBlockEntity::getPickedUpAt).reversed());

        // The back layer: the blocks farthest from the open side. For a 1 deep bucket the same as the front.
        Direction facing = getBlockState().getValue(ExcavatorBucketBlock.FACING);
        Direction right = BucketGroup.axes(getBlockState()).right();
        int backLayer = Integer.MAX_VALUE;
        for (ExcavatorBucketBlockEntity member : members) {
            backLayer = Math.min(backLayer, BucketGroup.along(member.getBlockPos().subtract(getBlockPos()), facing));
        }
        Vec3 backward = Vec3.atLowerCornerOf(facing.getOpposite().getNormal()).scale(RELEASE_DISTANCE);
        Map<Integer, List<Vec3>> columns = new TreeMap<>();
        for (ExcavatorBucketBlockEntity member : members) {
            BlockPos offset = member.getBlockPos().subtract(getBlockPos());
            if (BucketGroup.along(offset, facing) != backLayer) {
                continue;
            }
            int column = BucketGroup.along(offset, right);
            Vec3 worldPoint = toWorld(member.getBlockPos().getCenter().add(backward));
            columns.computeIfAbsent(column, key -> new ArrayList<>()).add(worldPoint);
        }

        int capacity = getGroupCapacity();
        int next = 0;
        for (List<Vec3> points : columns.values()) {
            // As over the lip: the emptier the bucket, the steeper it has to be tipped back.
            if (next >= filled.size() || !isSteepEnough(downward, filled.size() - next, capacity)) {
                break;
            }
            points.sort(Comparator.comparingDouble((Vec3 point) -> point.y));
            for (Vec3 point : points) {
                BlockPos place = BlockPos.containing(point);
                if (isFreeForRelease(serverLevel, place)) {
                    filled.get(next).releaseContent(serverLevel, place);
                    next++;
                    break;
                }
            }
        }
    }

    /**
     * True if a bucket holding this many blocks lets one go when tipped this far.
     * A full bucket needs the smallest angle; the needed angle grows evenly as it empties.
     */
    private static boolean isSteepEnough(double downward, int held, int capacity) {
        return TipAngle.isSteepEnough(downward, held, capacity);
    }

    /** True if a released block may appear here: the place is loaded and holds air or something replaceable. */
    private static boolean isFreeForRelease(ServerLevel serverLevel, BlockPos place) {
        if (serverLevel.isOutsideBuildHeight(place) || !serverLevel.isLoaded(place)) {
            return false;
        }
        return serverLevel.getBlockState(place).canBeReplaced();
    }

    /** Takes the content out of this block and lets it fall from the given place in the world. */
    private void releaseContent(ServerLevel serverLevel, BlockPos place) {
        if (storedState == null) {
            return;
        }
        FallingMaterialEntity.spawn(serverLevel, place, storedState, storedBlockEntityData);
        storedState = null;
        storedBlockEntityData = null;
        changed();
    }

    // --------------------------------------------------------------- catching

    /** True while the bucket keeps its load although it is tipped, because it dug while tipped. */
    private boolean isHoldingLoad() {
        ExcavatorBucketBlockEntity anchor = getAnchor();
        return anchor != null && anchor.holdUntilLevel;
    }

    /**
     * Takes in falling material that has reached this block's open face, as
     * long as the bucket has room. The material is stored like a dug block and
     * never becomes a block in the world.
     *
     * The bucket looks for the material, not the other way round: falling
     * material lives in the normal world, and this block already knows where
     * its open face is there.
     *
     * @param worldFaceCentre the middle of this block's open face, in the world
     */
    private void catchFallingMaterial(ServerLevel serverLevel, Vec3 worldFaceCentre) {
        AABB catchZone = AABB.ofSize(worldFaceCentre, CATCH_ZONE_SIZE, CATCH_ZONE_SIZE, CATCH_ZONE_SIZE);
        List<FallingMaterialEntity> found = serverLevel.getEntitiesOfClass(
            FallingMaterialEntity.class,
            catchZone,
            // The middle of the falling block has to be inside the zone, not just a corner of it.
            entity -> entity.isAlive() && catchZone.contains(entity.getBoundingBox().getCenter())
        );
        for (FallingMaterialEntity entity : found) {
            BlockState carried = entity.getCarriedState();
            if (carried.isAir()) {
                continue;
            }
            ExcavatorBucketBlockEntity receiver = findFreeMember();
            if (receiver == null) {
                // Full: whatever else comes down falls on and lands as usual.
                return;
            }
            receiver.setContent(carried, entity.getCarriedBlockData(), serverLevel.getGameTime());
            entity.discard();
        }
    }

    /** The world blocks that this block's part of the dig area currently reaches. */
    private Set<BlockPos> digAreaTargets(Vec3 localCentre, Direction facing) {
        BucketGroup.Axes axes = BucketGroup.axes(getBlockState());
        Vec3 right = Vec3.atLowerCornerOf(axes.right().getNormal());
        Vec3 up = Vec3.atLowerCornerOf(axes.up().getNormal());
        Vec3 forward = Vec3.atLowerCornerOf(facing.getNormal());
        int scale = getGroupSize();

        Set<BlockPos> targets = new LinkedHashSet<>();

        // The open face: a 3 x 3 grid of points just in front of it.
        double faceDistance = 0.5 + FACE_REACH * scale;
        for (double r : FACE_SAMPLES) {
            for (double u : FACE_SAMPLES) {
                Vec3 local = localCentre.add(right.scale(r)).add(up.scale(u)).add(forward.scale(faceDistance));
                targets.add(BlockPos.containing(toWorld(local)));
            }
        }

        // The teeth: only the bottom row of the bucket has them.
        if (BucketGroup.isBottomRow(getBlockState(), anchorOffset)) {
            double teethDistance = 0.5 + TEETH_REACH * BucketTeeth.lengthScale(scale);
            for (double r : FACE_SAMPLES) {
                Vec3 local = localCentre.add(right.scale(r)).add(up.scale(TEETH_HEIGHT))
                    .add(forward.scale(teethDistance));
                targets.add(BlockPos.containing(toWorld(local)));
            }
        }
        return targets;
    }

    /**
     * Records where the dig point is and tells whether the bucket is moving into
     * material: open side first (pushing) or teeth first (scooping, as when the
     * bucket turns). Moving sideways along the teeth, roof first or backward does
     * not count, and neither does shaking on the spot.
     *
     * The dig point is watched, not the block's centre, because a bucket that
     * turns on the spot moves its mouth while its centre stays where it is.
     * Must run every tick, full or empty, so the record has no gaps.
     */
    private boolean updatePush(Vec3 worldDigPoint, Vec3 openSideDirection, Vec3 teethDirection) {
        pushTracker.update(worldDigPoint);
        if (!pushTracker.isMoving()) {
            return false;
        }
        // How much of the movement points out of the open side, and toward the teeth edge.
        double forward = pushTracker.share(openSideDirection);
        double towardTeeth = pushTracker.share(teethDirection);

        boolean pushing = forward > PUSH_SHARE;
        boolean scooping = towardTeeth > SCOOP_SHARE && forward > -SCOOP_MAX_BACKWARD_SHARE;
        return pushing || scooping;
    }

    /**
     * Digs the block at this world position into the bucket, if it may be dug and the bucket has room.
     *
     * @return true if the block stays and is in the bucket's way: something solid
     *         that may not be dug, or that the full bucket has no room for
     */
    private boolean tryDig(ServerLevel serverLevel, BlockPos target, boolean tipped) {
        // Diggable, in the normal world, not unbreakable: the rules shared by all tools.
        if (!WorldDig.canTake(serverLevel, target)) {
            return WorldDig.isObstacle(serverLevel, target);
        }

        // Find room before touching the world: this block, or another block of the same bucket.
        ExcavatorBucketBlockEntity receiver = findFreeMember();
        if (receiver == null) {
            return WorldDig.isObstacle(serverLevel, target);
        }

        // Take the block with its extra data. No item drops; break particles and sound still play.
        WorldDig.DugBlock dug = WorldDig.take(serverLevel, target, true);
        if (dug == null) {
            return false;
        }
        ToolSounds.playMetalInMaterial(serverLevel, target);

        receiver.setContent(dug.state(), dug.blockEntityData(), serverLevel.getGameTime());

        // What stood on the dug block comes down (if switched on in the config).
        DigCollapse.collapseAbove(serverLevel, target);

        // Dug while pointing downward: keep the load until the bucket has been levelled,
        // or it would fall straight back into the hole it came from.
        if (tipped) {
            ExcavatorBucketBlockEntity anchor = getAnchor();
            if (anchor != null && !anchor.holdUntilLevel) {
                anchor.holdUntilLevel = true;
                anchor.setChanged();
            }
        }
        return false;
    }

    // --------------------------------------------------------------- breaking

    /**
     * Empties this block and returns what its content would drop if it were
     * broken in the world with an unenchanted shovel tool.
     */
    public List<ItemStack> removeContentAsBroken(ServerLevel serverLevel) {
        List<ItemStack> drops = new ArrayList<>();
        if (storedState == null) {
            return drops;
        }
        BlockPos pos = getBlockPos();

        BlockEntity storedBlockEntity = storedBlockEntityData == null ? null
            : BlockEntity.loadStatic(pos, storedState, storedBlockEntityData, serverLevel.registryAccess());

        drops.addAll(
            Block.getDrops(storedState, serverLevel, pos, storedBlockEntity, null, new ItemStack(Items.IRON_SHOVEL))
        );

        // Containers such as chests spill their items when broken. Shulker boxes
        // keep their items inside the dropped box instead, so they are skipped here.
        if (storedBlockEntity instanceof Container container && !(storedState.getBlock() instanceof ShulkerBoxBlock)) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty()) {
                    drops.add(stack);
                }
            }
        }

        storedState = null;
        storedBlockEntityData = null;
        setChanged();
        return drops;
    }

    /** Empties this block and drops its content into the world, as when the bucket block is broken. */
    public void dropContentAsBroken(ServerLevel serverLevel) {
        BlockPos pos = getBlockPos();
        for (ItemStack stack : removeContentAsBroken(serverLevel)) {
            Containers.dropItemStack(serverLevel, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
    }

    // ------------------------------------------------- saving and sending

    // Create's base class calls these two for both jobs: saving the block with the
    // world, and sending it to the players' games (then clientPacket is true).
    // The bucket writes the same data either way.

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        // Always written, so that "now empty" also reaches the client (empty updates are ignored).
        tag.putBoolean(TAG_HAS_CONTENT, storedState != null);
        if (storedState != null) {
            tag.put(TAG_STORED_BLOCK, NbtUtils.writeBlockState(storedState));
            tag.putLong(TAG_PICKED_UP_AT, pickedUpAt);
            if (storedBlockEntityData != null) {
                tag.put(TAG_STORED_BLOCK_ENTITY, storedBlockEntityData.copy());
            }
        }
        tag.putInt(TAG_ANCHOR_X, anchorOffset.getX());
        tag.putInt(TAG_ANCHOR_Y, anchorOffset.getY());
        tag.putInt(TAG_ANCHOR_Z, anchorOffset.getZ());
        tag.putInt(TAG_GROUP_HEIGHT, groupHeight);
        tag.putInt(TAG_GROUP_DEPTH, groupDepth);
        tag.putInt(TAG_GROUP_WIDTH, groupWidth);
        tag.putBoolean(TAG_DOOR, door);
        tag.putBoolean(TAG_DOOR_OPEN, doorOpen);
        tag.putFloat(TAG_DOOR_ANGLE, doorAngle);
        tag.putBoolean(TAG_HOLD_UNTIL_LEVEL, holdUntilLevel);
        look.write(tag, registries);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        storedState = null;
        storedBlockEntityData = null;
        pickedUpAt = 0;
        if (tag.contains(TAG_STORED_BLOCK, Tag.TAG_COMPOUND)) {
            BlockState state = NbtUtils.readBlockState(
                registries.lookupOrThrow(Registries.BLOCK), tag.getCompound(TAG_STORED_BLOCK)
            );
            if (!state.isAir()) {
                storedState = state;
                pickedUpAt = tag.getLong(TAG_PICKED_UP_AT);
                if (tag.contains(TAG_STORED_BLOCK_ENTITY, Tag.TAG_COMPOUND)) {
                    storedBlockEntityData = tag.getCompound(TAG_STORED_BLOCK_ENTITY).copy();
                }
            }
        }
        anchorOffset = new BlockPos(tag.getInt(TAG_ANCHOR_X), tag.getInt(TAG_ANCHOR_Y), tag.getInt(TAG_ANCHOR_Z));
        groupHeight = Math.max(1, tag.getInt(TAG_GROUP_HEIGHT));
        // Saved before 12 December 2026: buckets were as deep as they were high.
        groupDepth = tag.contains(TAG_GROUP_DEPTH) ? Math.max(1, tag.getInt(TAG_GROUP_DEPTH)) : groupHeight;
        groupWidth = Math.max(1, tag.getInt(TAG_GROUP_WIDTH));
        // A saved "Mount" from before 0.3 is simply not read: the mount is gone.
        door = tag.getBoolean(TAG_DOOR);
        boolean wasOpen = doorOpen;
        doorOpen = door && tag.getBoolean(TAG_DOOR_OPEN);
        doorAngle = doorOpen ? tag.getFloat(TAG_DOOR_ANGLE) : 0.0F;
        if (wasOpen != doorOpen && level != null && level.isClientSide()) {
            // Start the swing from where the door is now, if it was still moving.
            float now = AnimationTickHolder.getRenderTime(level);
            float sinceLast = now - doorMovedAt;
            doorMovedAt = sinceLast < DOOR_SWING_TICKS ? now - (DOOR_SWING_TICKS - sinceLast) : now;
        }
        holdUntilLevel = tag.getBoolean(TAG_HOLD_UNTIL_LEVEL);
        look.read(tag, registries);
        // Not saved: only ever in the data a Create contraption puts the block down with.
        if (tag.getBoolean(ContraptionTool.TAG_REGROUP_AFTER_MOVE)) {
            regroupAfterMove = true;
        }
    }

    // ------------------------------------------------------------------ Create Aeronautics

    /**
     * The rope end of this block. Set in addBehaviours, which runs before the
     * fields get their starting values, so it must not have one here.
     */
    private RopeStrandHolderBehavior ropeHolder;

    /** The plug-in parts of this block entity: the rope end. Called while the block entity is being created. */
    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        ropeHolder = new RopeStrandHolderBehavior(this);
        behaviours.add(ropeHolder);
    }

    @Override
    public RopeStrandHolderBehavior getBehavior() {
        return ropeHolder;
    }

    /** True if a rope is tied to this very block. */
    public boolean hasRope() {
        return ropeHolder != null && ropeHolder.isAttached();
    }

    /** Sable calls this once per server tick while the bucket is part of a Create Aeronautics vehicle. */
    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        if (level instanceof ServerLevel serverLevel && Sable.HELPER.getContaining(this) == subLevel) {
            tickOnSimulatedContraption(serverLevel, new SableToolHost(serverLevel));
        }
    }
}

package dev.rawrland.constructionsite.content.boom;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.ContraptionType;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.TranslatingContraption;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.rawrland.constructionsite.registry.ModBlocks;
import dev.rawrland.constructionsite.registry.ModContraptionTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import org.apache.commons.lang3.tuple.Pair;

/**
 * What a telescopic boom moves (add-telescopic-boom), made the same way as Create's
 * {@code PistonContraption}: the anchor is the boom's front block, and blocks start out
 * {@code startOffset} blocks ahead of it (the boom was already out that far), which is taken off
 * their positions so the contraption stands at the boom's offset.
 *
 * It carries the moving section itself as blocks (owner, 14 November 2026: "when the crane extends
 * it has no hitbox"): one invisible extension block per block of the section, in every column, so
 * the section is solid while it moves, and whatever is fastened to its visible part (glue, slime,
 * honey, torches, levers) moves with it. The boom draws the section. The part of the section still
 * inside the boom (or inside the triple boom's middle section) is added after the world blocks are
 * lifted ({@link #addHiddenSections}) and taken out again before the blocks are put down
 * ({@link #removeHiddenSections}), because Create puts every block of a contraption down and
 * would break whatever stands in its place.
 *
 * Going out, it pushes the line of blocks in front of the tip, like a piston. Going in, it is like
 * Create's Sticky Mechanical Piston: only the block right in front of the tip, and everything stuck
 * to that, comes back.
 *
 * Which section moves: the inner one of a double boom; on a triple boom the middle one (with the
 * inner inside it) up to the boom's length, then the inner one alone. The cells of the section
 * that stays out (the triple's middle section) and the boom's own blocks never move.
 */
public class TelescopeContraption extends TranslatingContraption {

    private Direction facing = Direction.NORTH;
    private int boomLength = 1;
    private int startOffset;
    /** How wide the boom is: 1 or 2. */
    private int size = 1;
    /** Going in: pull only what is stuck to the tip. */
    private boolean retracting;
    /** The first cell (counted out from the front block) of the moving section's visible part. */
    private int firstMoving = 1;
    /** The moving section's extension blocks: SIZE (12, 14 or 16). */
    private int across = 14;
    /** Which column carries the shaft. */
    private int shaftCorner;

    public TelescopeContraption() {
    }

    public TelescopeContraption(Direction facing, int boomLength, int startOffset, int size, boolean retracting,
                                int firstMoving, int across, int shaftCorner) {
        this.facing = facing;
        this.boomLength = boomLength;
        this.startOffset = startOffset;
        this.size = size;
        this.retracting = retracting;
        this.firstMoving = firstMoving;
        this.across = across;
        this.shaftCorner = shaftCorner;
    }

    /** The anchor of each column (corner 0 is the boom's anchor itself). */
    private BlockPos column(BlockPos anchor, int corner) {
        return BoomGroup.corner(anchor, facing, corner);
    }

    /** Collects the moving section's visible blocks, what is fastened to them, and what is in front of the tip. */
    @Override
    public boolean assemble(Level level, BlockPos pos) throws AssemblyException {
        // As Create's piston: going out, the search is led forwards (pushing the line in front).
        // Going in it is not led at all, so it does not drag rows of blocks behind what it pulls.
        if (!searchMovedStructure(level, pos, retracting ? null : facing)) {
            return false;
        }
        startMoving(level);
        return true;
    }

    @Override
    protected boolean addToInitialFrontier(Level level, BlockPos pos, Direction direction, Queue<BlockPos> frontier)
        throws AssemblyException {
        frontier.clear();
        int range = AllConfigs.server().kinetics.maxChassisRange.get();
        for (int corner = 0; corner < size * size; corner++) {
            BlockPos column = column(pos, corner);
            // The moving section's visible part: this boom's extension blocks.
            for (int ahead = firstMoving; ahead <= startOffset; ahead++) {
                BlockPos at = column.relative(facing, ahead);
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof BoomExtensionBlock && state.getValue(BoomExtensionBlock.FACING) == facing) {
                    frontier.add(at);
                }
            }
            // In front of the tip.
            for (int ahead = 1; ahead <= range; ahead++) {
                BlockPos current = column.relative(facing, startOffset + ahead);
                if (!level.isLoaded(current)) {
                    throw AssemblyException.unloadedChunk(current);
                }
                BlockState state = level.getBlockState(current);
                if (!BlockMovementChecks.isMovementNecessary(state, level, current)) {
                    break;
                }
                if (BlockMovementChecks.isBrittle(state)) {
                    break;
                }
                if (!BlockMovementChecks.isMovementAllowed(state, level, current)) {
                    if (retracting) {
                        // Going in, a block that cannot move simply stays.
                        break;
                    }
                    throw AssemblyException.unmovableBlock(current, state);
                }
                frontier.add(current);
                if (retracting) {
                    // Going in: just the block at the tip; what is stuck to it comes along by itself.
                    break;
                }
                if (BlockMovementChecks.isNotSupportive(state, facing)) {
                    break;
                }
            }
        }
        return true;
    }

    /** The boom's blocks and the cells of a section that stays out never move: glue on them pulls nothing along. */
    @Override
    protected boolean isAnchoringBlockAt(BlockPos pos) {
        if (anchor == null) {
            return false;
        }
        for (int corner = 0; corner < size * size; corner++) {
            BlockPos column = column(anchor, corner);
            for (int along = -(boomLength - 1); along < firstMoving; along++) {
                if (column.relative(facing, along).equals(pos)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void addBlock(Level level, BlockPos pos, Pair<StructureBlockInfo, BlockEntity> capture) {
        super.addBlock(level, pos.relative(facing, -startOffset), capture);
    }

    @Override
    public BlockPos toLocalPos(BlockPos globalPos) {
        return globalPos.subtract(anchor).relative(facing, -startOffset);
    }

    /** Where in the world the blocks are taken from: they start this far ahead of their local positions. */
    public BlockPos removalOffset() {
        return BlockPos.ZERO.relative(facing, startOffset);
    }

    // ------------------------------------------------------------- the hidden part of the section

    /** The extension block the moving section is made of, in a column. */
    private BlockState sectionState(int corner) {
        return ModBlocks.BOOM_EXTENSION.get().defaultBlockState()
            .setValue(BoomExtensionBlock.FACING, facing)
            .setValue(BoomExtensionBlock.SIZE, across)
            .setValue(BoomExtensionBlock.SHAFT, size < 2 || corner == shaftCorner);
    }

    /**
     * Adds the part of the moving section that is still inside the boom: the section is as long as
     * the boom. Called after the world blocks were lifted, so these never stand for real blocks.
     */
    public void addHiddenSections() {
        for (int corner = 0; corner < size * size; corner++) {
            BlockPos column = column(BlockPos.ZERO, corner);
            for (int ahead = startOffset - boomLength + 1; ahead < firstMoving; ahead++) {
                BlockPos local = column.relative(facing, ahead - startOffset);
                if (blocks.containsKey(local)) {
                    continue;
                }
                blocks.put(local, new StructureBlockInfo(local, sectionState(corner), null));
                bounds = bounds.minmax(new AABB(local));
            }
        }
    }

    /**
     * Takes out the section blocks that would be put down inside the boom (or the section that
     * stays out) when the boom stops this far out. Called just before the blocks are put down.
     */
    public void removeHiddenSections(int out) {
        List<BlockPos> hidden = new ArrayList<>();
        for (BlockPos local : blocks.keySet()) {
            StructureBlockInfo info = blocks.get(local);
            int along = local.getX() * facing.getStepX() + local.getY() * facing.getStepY() + local.getZ() * facing.getStepZ();
            if (info.state().getBlock() instanceof BoomExtensionBlock
                && info.state().getValue(BoomExtensionBlock.FACING) == facing && along + out < firstMoving) {
                hidden.add(local);
            }
        }
        hidden.forEach(blocks::remove);
    }

    // ------------------------------------------------------------- saving

    @Override
    public ContraptionType getType() {
        return ModContraptionTypes.TELESCOPE.get();
    }

    @Override
    public CompoundTag writeNBT(HolderLookup.Provider registries, boolean spawnPacket) {
        CompoundTag tag = super.writeNBT(registries, spawnPacket);
        tag.putInt("Facing", facing.get3DDataValue());
        tag.putInt("BoomLength", boomLength);
        tag.putInt("StartOffset", startOffset);
        tag.putInt("Size", size);
        tag.putBoolean("Retracting", retracting);
        tag.putInt("FirstMoving", firstMoving);
        tag.putInt("Across", across);
        tag.putInt("ShaftCorner", shaftCorner);
        return tag;
    }

    @Override
    public void readNBT(Level level, CompoundTag tag, boolean spawnData) {
        facing = Direction.from3DDataValue(tag.getInt("Facing"));
        boomLength = Math.max(1, tag.getInt("BoomLength"));
        startOffset = tag.getInt("StartOffset");
        size = Math.max(1, tag.getInt("Size"));
        retracting = tag.getBoolean("Retracting");
        firstMoving = tag.contains("FirstMoving") ? tag.getInt("FirstMoving") : 1;
        across = tag.contains("Across") ? tag.getInt("Across") : 14;
        shaftCorner = tag.getInt("ShaftCorner");
        super.readNBT(level, tag, spawnData);
    }

    public Direction getFacing() {
        return facing;
    }
}

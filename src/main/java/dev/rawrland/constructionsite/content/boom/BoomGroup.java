package dev.rawrland.constructionsite.content.boom;

import dev.rawrland.constructionsite.content.tool.CopycatRules;
import dev.rawrland.constructionsite.content.tool.CopycatToolBlock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which boom blocks belong together (add-telescopic-boom).
 *
 * Boom blocks of the same block (version and colour) in a straight row, all facing along the
 * row, are a column. A column on its own is a boom 1 block wide, 1 to {@link #MAX_LENGTH} blocks
 * long; a longer column is cut into booms from the front.
 *
 * Four columns side by side in a square, their fronts in line and all as long as each other, are
 * one boom 2 x 2 blocks wide, up to {@link #MAX_LENGTH_LARGE} long (owner, 11 November 2026). The
 * square only counts if no other column with its front in line lies right beside it, so a wider
 * wall of boom blocks stays single booms and every block always belongs to one boom only.
 *
 * Seen from behind the boom, the square's corners are numbered 0 bottom left, 1 bottom right,
 * 2 top left and 3 top right ({@link #right} and {@link #up}). The front block of corner 0 is the
 * boom's anchor: it owns the moving part, the settings and the drawing.
 *
 * The grouping is worked out once when boom blocks change ({@link #regroup}), not every time it is
 * needed, and kept in every block (owner, 14 November 2026: "buggy when adding or breaking
 * blocks"), like the Dump Body. So a slice of four going in or coming out is one change, not four
 * booms falling apart and joining again. Everything else asks {@link #get}.
 */
public final class BoomGroup {

    /** The longest boom 1 x 1 wide (owner, 11 November 2026). */
    public static final int MAX_LENGTH = 12;
    /** The longest boom 2 x 2 wide (owner, 11 November 2026). */
    public static final int MAX_LENGTH_LARGE = 20;
    /** How far a column is followed at most; columns are short, this only stops runaway searches. */
    private static final int SEARCH_LIMIT = 256;
    /** How many joined boom blocks one regrouping looks at, at most. */
    private static final int COMPONENT_LIMIT = 4096;

    /**
     * A boom: its anchor (front block of corner 0), the direction it extends, how many blocks long
     * it is, and how wide (1 or 2).
     */
    public record Boom(BlockPos anchor, Direction facing, int length, int size) {

        /** The front block of a corner's column (0 for a boom 1 wide). */
        public BlockPos front(int corner) {
            return corner(anchor, facing, size == 1 ? 0 : corner);
        }

        /** The rearmost block of a corner's column. */
        public BlockPos rear(int corner) {
            return front(corner).relative(facing, -(length - 1));
        }

        /** The corners this boom has: just 0, or 0 to 3. */
        public int corners() {
            return size * size;
        }

        /** The front blocks of all its columns. */
        public List<BlockPos> fronts() {
            List<BlockPos> fronts = new ArrayList<>(corners());
            for (int corner = 0; corner < corners(); corner++) {
                fronts.add(front(corner));
            }
            return fronts;
        }

        /** Which corner's column a position is in, or -1 if it is not one of this boom's blocks. */
        public int cornerOf(BlockPos pos) {
            for (int corner = 0; corner < corners(); corner++) {
                BlockPos back = front(corner).subtract(pos);
                int along = back.getX() * facing.getStepX() + back.getY() * facing.getStepY() + back.getZ() * facing.getStepZ();
                if (along >= 0 && along < length && front(corner).relative(facing, -along).equals(pos)) {
                    return corner;
                }
            }
            return -1;
        }

        public boolean contains(BlockPos pos) {
            return cornerOf(pos) >= 0;
        }

        /** Every block of this boom. */
        public List<BlockPos> blocks() {
            List<BlockPos> blocks = new ArrayList<>(corners() * length);
            for (int corner = 0; corner < corners(); corner++) {
                for (int back = 0; back < length; back++) {
                    blocks.add(front(corner).relative(facing, -back));
                }
            }
            return blocks;
        }

        /** The longest this boom could be, for its width. */
        public int maxLength() {
            return BoomGroup.maxLength(size);
        }
    }

    private BoomGroup() {
    }

    public static int maxLength(int size) {
        return size >= 2 ? MAX_LENGTH_LARGE : MAX_LENGTH;
    }

    /** "Right" seen from behind a boom extending this way. For booms pointing up or down: east. */
    public static Direction right(Direction facing) {
        return facing.getAxis().isVertical() ? Direction.EAST : facing.getClockWise();
    }

    /**
     * "Up" seen from behind a boom extending this way. For booms pointing up: south; pointing
     * down: north (so that right and up turn the same way round the boom as they do sideways).
     */
    public static Direction up(Direction facing) {
        if (facing == Direction.UP) {
            return Direction.SOUTH;
        }
        if (facing == Direction.DOWN) {
            return Direction.NORTH;
        }
        return Direction.UP;
    }

    /** The block a corner's column has at the same place along the boom as pos (pos being in corner 0). */
    public static BlockPos corner(BlockPos pos, Direction facing, int corner) {
        return pos.relative(right(facing), corner & 1).relative(up(facing), corner >> 1);
    }

    /**
     * The boom the block at a position belongs to, as last worked out: kept in the block. Null if
     * it is not a boom block, or its boom has not been worked out yet (just placed).
     */
    @Nullable
    public static Boom get(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TelescopicBoomBlockEntity be ? be.group() : null;
    }

    /**
     * Works out the booms again for all boom blocks joined to seed (same block and facing), and
     * keeps the result in each of them. A boom whose shape changes while it is out first pulls in,
     * with its old layout, like breaking a piston. A 2 x 2 boom keeps its shaft's corner when it
     * grows or gets shorter; a boom that falls apart becomes single booms with the shaft in each.
     */
    public static void regroup(Level level, BlockPos seed) {
        BlockState like = level.getBlockState(seed);
        if (level.isClientSide || !(like.getBlock() instanceof TelescopicBoomBlock)) {
            return;
        }
        // All boom blocks joined to the seed.
        Set<BlockPos> members = new LinkedHashSet<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        todo.add(seed.immutable());
        while (!todo.isEmpty() && members.size() < COMPONENT_LIMIT) {
            BlockPos pos = todo.poll();
            if (!members.add(pos)) {
                continue;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!members.contains(next) && same(level, next, like)) {
                    todo.add(next);
                }
            }
        }
        // Their booms now.
        Map<BlockPos, Boom> groups = new LinkedHashMap<>();
        for (BlockPos pos : members) {
            if (!groups.containsKey(pos)) {
                Boom boom = find(level, pos);
                for (BlockPos block : boom.blocks()) {
                    groups.put(block, boom);
                }
            }
        }
        // Old booms that change shape while out: pull in first, with the old layout.
        Map<BlockPos, TelescopicBoomBlockEntity> oldAnchors = new HashMap<>();
        for (BlockPos pos : members) {
            Boom old = get(level, pos);
            if (old != null && level.getBlockEntity(old.anchor()) instanceof TelescopicBoomBlockEntity anchor
                && anchor.isOwnAnchor()) {
                oldAnchors.put(old.anchor(), anchor);
            }
        }
        for (TelescopicBoomBlockEntity anchor : oldAnchors.values()) {
            if (!anchor.group().equals(groups.get(anchor.getBlockPos())) && anchor.isOut()) {
                anchor.collapse();
            }
        }
        // The shaft's corner: kept from the 2 x 2 boom it was before (grown or shortened).
        Map<BlockPos, Integer> shafts = new HashMap<>();
        for (Boom boom : new LinkedHashSet<>(groups.values())) {
            if (boom.size() < 2) {
                continue;
            }
            for (BlockPos block : boom.blocks()) {
                Boom old = get(level, block);
                TelescopicBoomBlockEntity oldAnchor = old == null ? null : oldAnchors.get(old.anchor());
                if (oldAnchor != null && old.size() >= 2) {
                    shafts.put(boom.anchor(), oldAnchor.shaftCorner());
                    break;
                }
            }
            if (!shafts.containsKey(boom.anchor())) {
                // Its old anchor was taken away (the front slice): the blocks remember the corner.
                for (BlockPos block : boom.blocks()) {
                    if (level.getBlockEntity(block) instanceof TelescopicBoomBlockEntity be) {
                        int remembered = be.takeRememberedShaft();
                        if (remembered >= 0) {
                            shafts.put(boom.anchor(), remembered);
                        }
                    }
                }
            }
        }
        for (BlockPos pos : members) {
            if (level.getBlockEntity(pos) instanceof TelescopicBoomBlockEntity be) {
                be.takeRememberedShaft();
            }
        }
        // While the blocks still know their old booms: one look for each boom.
        if (like.getBlock() instanceof CopycatToolBlock) {
            shareLooks(level, seed, groups);
        }
        // Keep the result in every block, then set the shafts.
        for (Map.Entry<BlockPos, Boom> entry : groups.entrySet()) {
            if (level.getBlockEntity(entry.getKey()) instanceof TelescopicBoomBlockEntity be) {
                be.setGroup(entry.getValue());
            }
        }
        for (Boom boom : new LinkedHashSet<>(groups.values())) {
            if (level.getBlockEntity(boom.anchor()) instanceof TelescopicBoomBlockEntity anchor) {
                anchor.setShaftCorner(shafts.getOrDefault(boom.anchor(), 0));
                anchor.syncStates(boom);
            }
        }
    }

    /**
     * One look for each joined copycat boom. Unlike the other tools, a boom can also fall apart because a
     * block is placed (a column beside a 2 x 2 boom, or a row that is cut at another place): then the look
     * comes off all of the old boom, as when it is broken.
     */
    private static void shareLooks(Level level, BlockPos seed, Map<BlockPos, Boom> groups) {
        Map<Boom, List<TelescopicBoomBlockEntity>> booms = new LinkedHashMap<>();
        Set<Boom> before = new LinkedHashSet<>();
        for (Map.Entry<BlockPos, Boom> entry : groups.entrySet()) {
            if (level.getBlockEntity(entry.getKey()) instanceof TelescopicBoomBlockEntity be) {
                booms.computeIfAbsent(entry.getValue(), b -> new ArrayList<>()).add(be);
                if (be.group() != null) {
                    before.add(be.group());
                }
            }
        }
        List<List<TelescopicBoomBlockEntity>> broken = new ArrayList<>();
        for (Boom old : before) {
            List<TelescopicBoomBlockEntity> members = new ArrayList<>();
            Set<Boom> now = new LinkedHashSet<>();
            for (BlockPos pos : old.blocks()) {
                // Only a boom that is still complete: after a contraption turned it, the blocks do not
                // agree on their old boom, and nothing was broken.
                if (!(level.getBlockEntity(pos) instanceof TelescopicBoomBlockEntity be) || !old.equals(be.group())) {
                    now.clear();
                    break;
                }
                members.add(be);
                now.add(groups.get(pos));
            }
            if (now.size() > 1) {
                broken.add(members);
            }
        }
        CopycatRules.share(level, seed, booms.values(), broken);
    }

    /** A boom block was placed or taken away here: the boom blocks around it work out their booms again. */
    static void markAround(Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction)) instanceof TelescopicBoomBlockEntity be) {
                be.markRegroup();
            }
        }
    }

    /** The boom the block at a position belongs to by the joining rules, worked out from the blocks in the world. */
    public static Boom find(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof TelescopicBoomBlock)) {
            return null;
        }
        Direction facing = state.getValue(TelescopicBoomBlock.FACING);
        // To the front of the column, and its whole length.
        int ahead = 0;
        while (ahead < SEARCH_LIMIT && same(level, pos.relative(facing, ahead + 1), state)) {
            ahead++;
        }
        BlockPos columnFront = pos.relative(facing, ahead);
        int columnLength = columnLength(level, columnFront, state);

        // Part of a 2 x 2 boom? Try the four squares this column could be a corner of.
        Direction right = right(facing);
        Direction up = up(facing);
        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = 0; dx >= -1; dx--) {
                BlockPos origin = columnFront.relative(right, dx).relative(up, dy);
                if (isSquare(level, origin, facing, state, columnLength)) {
                    int group = ahead / MAX_LENGTH_LARGE;
                    BlockPos anchor = origin.relative(facing, -group * MAX_LENGTH_LARGE);
                    int length = Math.min(MAX_LENGTH_LARGE, columnLength - group * MAX_LENGTH_LARGE);
                    return new Boom(anchor, facing, length, 2);
                }
            }
        }

        // A boom 1 wide: the column is cut into booms of 12 from the front.
        int group = ahead / MAX_LENGTH;
        BlockPos anchor = columnFront.relative(facing, -group * MAX_LENGTH);
        int length = Math.min(MAX_LENGTH, columnLength - group * MAX_LENGTH);
        return new Boom(anchor, facing, length, 1);
    }

    /**
     * Whether the four columns with corner 0's front at origin are a 2 x 2 boom: all four fronts
     * in line, all as long as each other, and no other column with its front in line beside them.
     */
    private static boolean isSquare(BlockGetter level, BlockPos origin, Direction facing, BlockState like, int length) {
        for (int corner = 0; corner < 4; corner++) {
            BlockPos front = corner(origin, facing, corner);
            if (!isFront(level, front, facing, like) || columnLength(level, front, like) != length) {
                return false;
            }
        }
        // Right beside the square: two on each of its four sides.
        Direction right = right(facing);
        Direction up = up(facing);
        int[][] beside = {{-1, 0}, {-1, 1}, {2, 0}, {2, 1}, {0, -1}, {1, -1}, {0, 2}, {1, 2}};
        for (int[] at : beside) {
            if (isFront(level, origin.relative(right, at[0]).relative(up, at[1]), facing, like)) {
                return false;
            }
        }
        return true;
    }

    /** Whether pos is a boom block like the given one with no block of the same column in front of it. */
    private static boolean isFront(BlockGetter level, BlockPos pos, Direction facing, BlockState like) {
        return same(level, pos, like) && !same(level, pos.relative(facing), like);
    }

    /** How many blocks long a column is, back from its front block. */
    private static int columnLength(BlockGetter level, BlockPos front, BlockState like) {
        Direction facing = like.getValue(TelescopicBoomBlock.FACING);
        int length = 1;
        while (length < SEARCH_LIMIT && same(level, front.relative(facing, -length), like)) {
            length++;
        }
        return length;
    }

    private static boolean same(BlockGetter level, BlockPos pos, BlockState like) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() == like.getBlock()
            && state.getValue(TelescopicBoomBlock.FACING) == like.getValue(TelescopicBoomBlock.FACING);
    }
}

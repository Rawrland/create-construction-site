package dev.rawrland.constructionsite.content.bucket;

import dev.rawrland.constructionsite.content.tool.CopycatRules;
import dev.rawrland.constructionsite.content.tool.CopycatToolBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.rawrland.constructionsite.Config;

/**
 * Decides which bucket blocks belong together.
 *
 * Bucket blocks that touch and face the same way are divided into "joined"
 * buckets of the allowed sizes, biggest first. Sizes are high x deep x wide. Height and
 * depth are each 1 up to the configured size (bucketMaxSize, 3 by default, at most 10), on
 * their own. The bigger of the two is the bucket's size: it may be up to twice that plus one
 * wide, but never wider than 10 (owner, 12 December 2026). At least two blocks.
 * Blocks that fit into no allowed size stay single buckets.
 */
public final class BucketGroup {

    /** The highest and deepest bucket the config allows at all, in blocks. */
    public static final int MAX_HEIGHT = 10;

    /** The widest bucket, in blocks. */
    public static final int MAX_WIDTH = 10;

    /** Flood fill stops here. Room for several of the largest buckets (1000 blocks each) side by side. */
    private static final int SEARCH_LIMIT = 8192;

    /**
     * Set while the bucket item places a whole row: the blocks join once, at the end, instead of
     * once per block. Only touched on the server thread.
     */
    static boolean suppressRegroup;

    private BucketGroup() {
    }

    /**
     * The bucket's own directions. "back" points away from the open side,
     * "up" is up (the teeth are at the bottom), "right" runs along the row of teeth.
     */
    public record Axes(Direction right, Direction up, Direction back) {
    }

    public static Axes axes(BlockState state) {
        Direction back = state.getValue(ExcavatorBucketBlock.FACING).getOpposite();
        Direction up = Direction.UP;
        return new Axes(cross(up, back), up, back);
    }

    /** The direction at right angles to both, following the right-hand rule. */
    private static Direction cross(Direction a, Direction b) {
        Vec3i c = a.getNormal().cross(b.getNormal());
        Direction result = Direction.fromDelta(c.getX(), c.getY(), c.getZ());
        return result == null ? Direction.EAST : result;
    }

    /** How far a position lies along a direction, in blocks. */
    public static int along(BlockPos pos, Direction direction) {
        Vec3i n = direction.getNormal();
        return pos.getX() * n.getX() + pos.getY() * n.getY() + pos.getZ() * n.getZ();
    }

    private static boolean matches(BlockState state, BlockState other) {
        return other.getBlock() == state.getBlock()
            && other.getValue(ExcavatorBucketBlock.FACING) == state.getValue(ExcavatorBucketBlock.FACING);
    }

    /**
     * A bucket's size: the bigger of its height and depth. It decides the teeth, the edge and how
     * wide the bucket may get (owner, 12 December 2026).
     */
    public static int size(int height, int depth) {
        return Math.max(height, depth);
    }

    public static boolean isAllowedSize(int height, int depth, int width) {
        int max = Config.bucketMaxSize();
        if (height < 1 || depth < 1 || width < 1 || height > max || depth > max) {
            return false;
        }
        // At most twice its size plus one wide, never wider than 10, and at least two blocks.
        return width <= Math.min(2 * size(height, depth) + 1, MAX_WIDTH) && height * depth * width >= 2;
    }

    /** A bucket-to-be: its anchor (bottom front left block), its height, depth and width. */
    private record Box(BlockPos anchor, int height, int depth, int width) {
        int volume() {
            return height * depth * width;
        }
    }

    /**
     * Every allowed size as {height, depth, width}, ordered by number of blocks, biggest first; of
     * equal ones the higher, then the deeper first. Worked out each time, as the config can change
     * while the game runs.
     */
    private static int[][] sizesBiggestFirst() {
        List<int[]> sizes = new ArrayList<>();
        for (int height = 1; height <= MAX_HEIGHT; height++) {
            for (int depth = 1; depth <= MAX_HEIGHT; depth++) {
                for (int width = 1; width <= MAX_WIDTH; width++) {
                    if (isAllowedSize(height, depth, width)) {
                        sizes.add(new int[] {height, depth, width});
                    }
                }
            }
        }
        sizes.sort(Comparator.<int[]>comparingInt(size -> -size[0] * size[1] * size[2])
            .thenComparingInt(size -> -size[0])
            .thenComparingInt(size -> -size[1]));
        return sizes.toArray(new int[0][]);
    }

    private static List<BlockPos> positions(Box box, Axes axes) {
        List<BlockPos> result = new ArrayList<>(box.volume());
        for (int r = 0; r < box.width(); r++) {
            for (int u = 0; u < box.height(); u++) {
                for (int b = 0; b < box.depth(); b++) {
                    result.add(box.anchor().relative(axes.right(), r).relative(axes.up(), u).relative(axes.back(), b));
                }
            }
        }
        return result;
    }

    /**
     * Looks at all bucket blocks connected to the one at {@code start} and divides
     * them into buckets, the way Create's vaults and tanks divide up:
     * the biggest allowed bucket that fits is formed first, then the next biggest
     * from what is left, and so on. Blocks that fit nowhere stay single buckets.
     *
     * A bucket that already exists is never cut apart by this. It either stays as
     * it is or becomes part of a bigger bucket as a whole.
     *
     * Call on the server after a bucket block was placed, or for the neighbours
     * of a bucket block that was removed.
     */
    public static void regroup(Level level, BlockPos start) {
        if (level.isClientSide || suppressRegroup) {
            return;
        }
        BlockState startState = level.getBlockState(start);
        if (!(startState.getBlock() instanceof ExcavatorBucketBlock)) {
            return;
        }
        Axes axes = axes(startState);

        // 1. Collect the connected bucket blocks that face the same way.
        Set<BlockPos> cluster = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        cluster.add(start.immutable());
        open.add(start.immutable());
        while (!open.isEmpty() && cluster.size() < SEARCH_LIMIT) {
            BlockPos current = open.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (cluster.contains(next) || !level.isLoaded(next)) {
                    continue;
                }
                if (matches(startState, level.getBlockState(next))) {
                    cluster.add(next);
                    open.add(next);
                }
            }
        }

        // A fixed order (left to right, bottom to top, front to back), so the result never depends on chance.
        List<BlockPos> ordered = new ArrayList<>(cluster);
        ordered.sort(Comparator.<BlockPos>comparingInt(pos -> along(pos, axes.right()))
            .thenComparingInt(pos -> along(pos, axes.up()))
            .thenComparingInt(pos -> along(pos, axes.back())));

        // 2. Find the buckets that exist right now and are still complete.
        Map<BlockPos, Box> existingAt = new HashMap<>();
        List<Box> existing = new ArrayList<>();
        for (BlockPos pos : ordered) {
            if (existingAt.containsKey(pos) || !(level.getBlockEntity(pos) instanceof ExcavatorBucketBlockEntity bucket)
                || !bucket.isJoined()) {
                continue;
            }
            Box box = new Box(pos.offset(bucket.getAnchorOffset()), bucket.getGroupHeight(), bucket.getGroupDepth(),
                bucket.getGroupWidth());
            if (!isAllowedSize(box.height(), box.depth(), box.width())) {
                continue;
            }
            List<BlockPos> members = positions(box, axes);
            boolean complete = true;
            for (BlockPos member : members) {
                if (!cluster.contains(member) || existingAt.containsKey(member)
                    || !(level.getBlockEntity(member) instanceof ExcavatorBucketBlockEntity other)
                    || !other.isJoined()
                    || !member.offset(other.getAnchorOffset()).equals(box.anchor())
                    || other.getGroupHeight() != box.height() || other.getGroupDepth() != box.depth()
                    || other.getGroupWidth() != box.width()) {
                    complete = false;
                    break;
                }
            }
            if (complete) {
                existing.add(box);
                for (BlockPos member : members) {
                    existingAt.put(member, box);
                }
            }
        }

        // 3. Hand out the blocks, biggest bucket first.
        //    With height and depth free there are hundreds of sizes, so each block first gets how far
        //    the cluster's blocks reach from it to the right, up and back. A place where they do not
        //    reach far enough is skipped at once; the counts only shrink as blocks are handed out,
        //    so counting once is enough to rule places out. "ordered" puts each block's neighbour to
        //    the right, above and behind after it, so one pass from the end counts all three.
        int count = ordered.size();
        Map<BlockPos, Integer> indexOf = new HashMap<>(count * 2);
        for (int i = 0; i < count; i++) {
            indexOf.put(ordered.get(i), i);
        }
        int[] reachRight = new int[count];
        int[] reachUp = new int[count];
        int[] reachBack = new int[count];
        for (int i = count - 1; i >= 0; i--) {
            BlockPos pos = ordered.get(i);
            reachRight[i] = 1 + reachOf(indexOf, reachRight, pos.relative(axes.right()));
            reachUp[i] = 1 + reachOf(indexOf, reachUp, pos.relative(axes.up()));
            reachBack[i] = 1 + reachOf(indexOf, reachBack, pos.relative(axes.back()));
        }
        boolean[] taken = new boolean[count];
        Map<BlockPos, Box> assigned = new HashMap<>();
        for (int[] size : sizesBiggestFirst()) {
            int height = size[0];
            int depth = size[1];
            int width = size[2];
            // Not enough blocks left for this size at all: skip it (owner's 10 x 10 test, 11 December 2026).
            if (count - assigned.size() < height * depth * width) {
                continue;
            }
            // Try the places of existing buckets of this size first, so they stay where they are.
            List<Integer> anchors = new ArrayList<>();
            for (Box box : existing) {
                if (box.height() == height && box.depth() == depth && box.width() == width) {
                    anchors.add(indexOf.get(box.anchor()));
                }
            }
            for (int i = 0; i < count; i++) {
                anchors.add(i);
            }
            for (int i : anchors) {
                if (taken[i] || reachRight[i] < width || reachUp[i] < height || reachBack[i] < depth) {
                    continue;
                }
                BlockPos anchor = ordered.get(i);
                // A cheap test next, without making a list: most places fail at once.
                if (!mayFit(anchor, height, depth, width, axes, cluster, assigned)) {
                    continue;
                }
                Box candidate = new Box(anchor, height, depth, width);
                List<BlockPos> members = positions(candidate, axes);
                if (fits(members, cluster, assigned, existingAt, axes)) {
                    for (BlockPos member : members) {
                        assigned.put(member, candidate);
                        taken[indexOf.get(member)] = true;
                    }
                }
            }
        }

        // A joined bucket is a door bucket if any of its blocks already was one,
        // so a block added to a door bucket becomes part of the door bucket.
        Map<Box, Boolean> doorOf = new HashMap<>();
        for (BlockPos pos : ordered) {
            Box box = assigned.get(pos);
            if (box != null && level.getBlockEntity(pos) instanceof ExcavatorBucketBlockEntity bucket && bucket.isDoorBucket()) {
                doorOf.put(box, true);
            }
        }

        // Before the old sizes are overwritten: a joined copycat tool has one look.
        if (startState.getBlock() instanceof CopycatToolBlock) {
            Map<Box, List<ExcavatorBucketBlockEntity>> tools = new LinkedHashMap<>();
            for (BlockPos pos : ordered) {
                Box box = assigned.get(pos);
                if (box != null && level.getBlockEntity(pos) instanceof ExcavatorBucketBlockEntity tool) {
                    tools.computeIfAbsent(box, b -> new ArrayList<>()).add(tool);
                }
            }
            CopycatRules.share(level, start, tools.values());
        }

        // 4. Tell every block what it now belongs to.
        for (BlockPos pos : ordered) {
            Box box = assigned.get(pos);
            boolean joined = box != null;
            BlockState state = level.getBlockState(pos);
            if (state.getValue(ExcavatorBucketBlock.JOINED) != joined) {
                // UPDATE_CLIENTS only: tell players, but do not notify neighbouring blocks.
                level.setBlock(pos, state.setValue(ExcavatorBucketBlock.JOINED, joined), Block.UPDATE_CLIENTS);
            }
            if (level.getBlockEntity(pos) instanceof ExcavatorBucketBlockEntity bucket) {
                if (joined) {
                    bucket.setGroup(box.anchor().subtract(pos), box.height(), box.depth(), box.width());
                    bucket.setDoorBucket(doorOf.getOrDefault(box, false));
                } else {
                    bucket.setGroup(BlockPos.ZERO, 1, 1, 1);
                }
            }
        }
    }

    /**
     * A quick first test for a bucket of this size at this place: every block is a free block of the
     * cluster. The far corner is looked at first, then all blocks, stopping at the first that is missing.
     * Uses one moving position instead of a list, so a failing place costs almost nothing.
     */
    private static boolean mayFit(BlockPos anchor, int height, int depth, int width, Axes axes, Set<BlockPos> cluster,
                                  Map<BlockPos, Box> assigned) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        at.set(anchor).move(axes.right(), width - 1).move(axes.up(), height - 1).move(axes.back(), depth - 1);
        if (!cluster.contains(at) || assigned.containsKey(at)) {
            return false;
        }
        for (int r = 0; r < width; r++) {
            for (int u = 0; u < height; u++) {
                for (int b = 0; b < depth; b++) {
                    at.set(anchor).move(axes.right(), r).move(axes.up(), u).move(axes.back(), b);
                    if (!cluster.contains(at) || assigned.containsKey(at)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * True if a new bucket may take exactly these blocks: all of them are bucket
     * blocks of this cluster, none is taken yet, and no existing bucket would be
     * cut apart (an existing bucket must lie completely inside or completely outside).
     */
    private static boolean fits(List<BlockPos> members, Set<BlockPos> cluster, Map<BlockPos, Box> assigned,
                                Map<BlockPos, Box> existingAt, Axes axes) {
        Set<BlockPos> memberSet = new HashSet<>(members);
        for (BlockPos member : members) {
            if (!cluster.contains(member) || assigned.containsKey(member)) {
                return false;
            }
        }
        Set<Box> touched = new HashSet<>();
        for (BlockPos member : members) {
            Box box = existingAt.get(member);
            if (box != null && touched.add(box)) {
                for (BlockPos other : positions(box, axes)) {
                    if (!memberSet.contains(other)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** How far the cluster's blocks reach from a position in one direction; 0 if it is not one of them. */
    private static int reachOf(Map<BlockPos, Integer> indexOf, int[] reach, BlockPos pos) {
        Integer index = indexOf.get(pos);
        return index == null ? 0 : reach[index];
    }

    /** All block positions of the bucket that the block at {@code self} belongs to. */
    public static List<BlockPos> members(BlockPos self, BlockState state, BlockPos anchorOffset, int height,
                                         int depth, int width) {
        List<BlockPos> result = new ArrayList<>(height * depth * width);
        if (!state.getValue(ExcavatorBucketBlock.JOINED)) {
            result.add(self);
            return result;
        }
        Axes axes = axes(state);
        BlockPos anchor = self.offset(anchorOffset);
        for (int r = 0; r < width; r++) {
            for (int u = 0; u < height; u++) {
                for (int b = 0; b < depth; b++) {
                    result.add(anchor.relative(axes.right(), r).relative(axes.up(), u).relative(axes.back(), b));
                }
            }
        }
        return result;
    }

    /**
     * The block positions of one slice of a bucket: all blocks at the same place
     * along the width as the block at {@code self}. A single bucket is its own slice.
     */
    public static List<BlockPos> slice(BlockPos self, BlockState state, BlockPos anchorOffset, int height, int depth) {
        List<BlockPos> result = new ArrayList<>(height * depth);
        if (!state.getValue(ExcavatorBucketBlock.JOINED)) {
            result.add(self);
            return result;
        }
        Axes axes = axes(state);
        BlockPos anchor = self.offset(anchorOffset);
        int column = along(self.subtract(anchor), axes.right());
        for (int u = 0; u < height; u++) {
            for (int b = 0; b < depth; b++) {
                result.add(anchor.relative(axes.right(), column).relative(axes.up(), u).relative(axes.back(), b));
            }
        }
        return result;
    }

    /** True if the block is in the bottom row of its bucket, the one with the teeth. */
    public static boolean isBottomRow(BlockState state, BlockPos anchorOffset) {
        if (!state.getValue(ExcavatorBucketBlock.JOINED)) {
            return true;
        }
        // anchorOffset points from this block to the anchor, which is in the bottom row.
        return along(anchorOffset, axes(state).up()) == 0;
    }

    /** True if the block at {@code self} is in the front layer, the one with the open side. */
    public static boolean isFrontLayer(BlockState state, BlockPos anchorOffset) {
        if (!state.getValue(ExcavatorBucketBlock.JOINED)) {
            return true;
        }
        // anchorOffset points from this block to the anchor, which is in the front layer.
        return along(anchorOffset, axes(state).back()) == 0;
    }
}

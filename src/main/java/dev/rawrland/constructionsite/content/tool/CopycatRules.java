package dev.rawrland.constructionsite.content.tool;

import com.simibubi.create.AllBlocks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.Tags;

/**
 * What every copycat tool does (add-copycat-tools, owner, 7 December 2026); the copycat blocks only pass on
 * what happens to them. The rules follow Create's copycats; see docs/notes/create-copycats.md.
 *
 * Right-click with a block copies its look onto the whole joined tool and uses up one block, however big the
 * tool is. With the same block again it turns the look. The wrench first takes the look off; without one it
 * does its usual job. When the tool breaks apart the look comes off all of it and the one block comes back: to
 * the player who did it, otherwise it drops.
 */
public final class CopycatRules {

    private CopycatRules() {
    }

    // ------------------------------------------------------- copying and turning

    /**
     * Right-click with an item.
     *
     * @param usual what the tool itself does with the item; only if that is nothing, a look is copied
     */
    public static ItemInteractionResult useItem(ItemInteractionResult usual, ItemStack stack, Level level, BlockPos pos, Player player) {
        if (usual != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION || !player.mayBuild()
            || !(level.getBlockEntity(pos) instanceof CopycatTool tool)) {
            return usual;
        }
        BlockState copied = accepted(level, pos, stack);
        if (copied == null) {
            return usual;
        }
        BlockState now = tool.look().state;
        if (now != null) {
            // The same block turns the look; any other is placed against the tool as usual.
            BlockState turned = now.is(copied.getBlock()) ? turn(now) : null;
            if (turned == null) {
                return usual;
            }
            if (!level.isClientSide) {
                tool.turnLook(turned);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.75F, 0.95F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            // Remembered in creative too, as in Create: nothing is used up then, but a player in survival
            // who takes the look off still gets the block.
            tool.applyLook(copied, stack.copyWithCount(1));
            level.playSound(null, pos, copied.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.75F);
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * As {@link #useItem}, for blocks that do something on every right-click or know no wrench (hooks,
     * Operator Console): the wrench takes the look off here already.
     */
    public static ItemInteractionResult useItemOrWrench(ItemInteractionResult usual, ItemStack stack, Level level, BlockPos pos, Player player) {
        if (usual == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && player.mayBuild()
            && stack.is(Tags.Items.TOOLS_WRENCH) && wrench(level, pos, player)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return useItem(usual, stack, level, pos, player);
    }

    /**
     * The look this item gives a copycat tool, or null if it cannot be copied. Asks Create's Copycat
     * Step, so it is always Create's own rule, with its tags copycat_allow and copycat_deny. The look
     * starts in the block's usual position: it belongs to the tool, not to the world, so it turns
     * with the tool by itself.
     */
    @Nullable
    private static BlockState accepted(Level level, BlockPos pos, ItemStack stack) {
        BlockState state = AllBlocks.COPYCAT_STEP.get().getAcceptedBlockState(level, pos, stack, null);
        return state == null || state.isAir() ? null : state;
    }

    /** The same look turned one step further (a log's direction, for example), or null if it cannot be turned. */
    @Nullable
    private static BlockState turn(BlockState look) {
        if (look.hasProperty(BlockStateProperties.FACING)) {
            return look.cycle(BlockStateProperties.FACING);
        }
        if (look.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return look.cycle(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (look.hasProperty(BlockStateProperties.AXIS)) {
            return look.cycle(BlockStateProperties.AXIS);
        }
        if (look.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)) {
            return look.cycle(BlockStateProperties.HORIZONTAL_AXIS);
        }
        if (look.hasProperty(BlockStateProperties.LIT)) {
            return look.cycle(BlockStateProperties.LIT);
        }
        return null;
    }

    // ------------------------------------------------------------- taking it off

    /** Wrench: takes the look off. False if there is none; then the wrench does its usual job. */
    public static boolean wrench(Level level, BlockPos pos, @Nullable Player player) {
        if (!(level.getBlockEntity(pos) instanceof CopycatTool tool) || tool.look().state == null) {
            return false;
        }
        if (!level.isClientSide) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(tool.look().state));
            handBack(level, pos, player, tool.clearLook());
        }
        return true;
    }

    /**
     * Call before a player breaks a block of the tool or picks up a part of it, which breaks the tool apart:
     * the look comes off all of it and the used block goes to the player.
     */
    public static void beforeBreaking(Level level, BlockPos pos, @Nullable Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CopycatTool tool) {
            handBack(level, pos, player, tool.clearLook());
        }
    }

    /**
     * Call when a block of the tool is removed, before its block entity goes. Any way but by a player
     * (explosion, drill): what is still there drops. After a player did it nothing is left, so nothing comes
     * twice. A contraption that only moves the tool keeps the look.
     */
    public static void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !movedByPiston && !level.isClientSide
            && level.getBlockEntity(pos) instanceof CopycatTool tool) {
            handBack(level, pos, null, tool.clearLook());
            handBack(level, pos, null, takeSpare(tool));
        }
    }

    // ------------------------------------------------------- two tools become one

    /**
     * Gives every joined tool one look: that of the biggest tool it is made of. One used block is kept for
     * it; any other is left over and handed out a tick later ({@link #tick}). Call while the block entities
     * still know the sizes from before.
     *
     * @param start a block of the tools, which hands out what is left over
     * @param tools the blocks of each tool as they belong together from now on
     */
    public static void share(Level level, BlockPos start, Collection<? extends List<? extends CopycatTool>> tools) {
        share(level, start, tools, List.of());
    }

    /**
     * As above, for tools that placing a block can also break apart (booms).
     *
     * @param broken the blocks of each tool that no longer is one: the look comes off all of it first
     */
    public static void share(Level level, BlockPos start, Collection<? extends List<? extends CopycatTool>> tools,
                             Collection<? extends List<? extends CopycatTool>> broken) {
        List<ItemStack> spare = new ArrayList<>();
        for (List<? extends CopycatTool> members : broken) {
            for (CopycatTool member : members) {
                if (!member.look().used.isEmpty()) {
                    spare.add(member.look().used);
                }
                member.setLook(null, ItemStack.EMPTY);
            }
        }
        for (List<? extends CopycatTool> members : tools) {
            CopycatTool biggest = null;
            for (CopycatTool member : members) {
                if (member.look().state != null && (biggest == null || member.lookSize() > biggest.lookSize())) {
                    biggest = member;
                }
            }
            if (biggest == null) {
                continue;
            }
            BlockState look = biggest.look().state;
            CopycatTool keeper = null;
            for (CopycatTool member : members) {
                if (member.look().used.isEmpty()) {
                    continue;
                }
                if (keeper == null && member.look().state == look) {
                    keeper = member;
                } else {
                    spare.add(member.look().used);
                }
            }
            for (CopycatTool member : members) {
                member.setLook(look, member == keeper ? member.look().used : ItemStack.EMPTY);
            }
        }
        if (spare.isEmpty()) {
            return;
        }
        // The block a player just placed hands it out, so it goes to that player.
        BlockPos at = start;
        for (List<? extends CopycatTool> members : tools) {
            for (CopycatTool member : members) {
                if (member.look().placedBy != null && member instanceof BlockEntity placed) {
                    at = placed.getBlockPos();
                }
            }
        }
        if (level.getBlockEntity(at) instanceof CopycatTool tool) {
            tool.look().spare.addAll(spare);
            level.scheduleTick(at, level.getBlockState(at).getBlock(), 1);
        }
    }

    /**
     * Remembers who placed the block for a moment, so a used block left over goes to that player. The
     * joining only runs after setPlacedBy (on booms in the next tick), so it cannot be handed over there.
     */
    public static void placedBy(Level level, BlockPos pos, Block block, @Nullable LivingEntity placer) {
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof CopycatTool tool) {
            tool.look().placedBy = player.getUUID();
            level.scheduleTick(pos, block, 2);
        }
    }

    /** The planned tick: hands out what was left over. */
    public static void tick(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof CopycatTool tool) {
            Player placer = tool.look().placedBy == null ? null : level.getPlayerByUUID(tool.look().placedBy);
            tool.look().placedBy = null;
            handBack(level, pos, placer, takeSpare(tool));
        }
    }

    /**
     * In the players' games: builds the block's model again after its look changed. Only for tools whose look
     * is part of the block model (hooks, Operator Console); the others are drawn anew every frame anyway.
     */
    public static void redraw(BlockEntity tool) {
        Level level = tool.getLevel();
        if (level != null && level.isClientSide) {
            tool.requestModelDataUpdate();
            level.sendBlockUpdated(tool.getBlockPos(), tool.getBlockState(), tool.getBlockState(), Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static List<ItemStack> takeSpare(CopycatTool tool) {
        List<ItemStack> taken = new ArrayList<>(tool.look().spare);
        tool.look().spare.clear();
        return taken;
    }

    /**
     * To the player if there is one: into the inventory, or dropped if that is full (placeItemBackInInventory
     * does both); in creative nothing comes back, as in Create. Without a player it drops at the tool.
     */
    private static void handBack(Level level, BlockPos pos, @Nullable Player player, List<ItemStack> used) {
        for (ItemStack stack : used) {
            if (player == null) {
                Block.popResource(level, pos, stack);
            } else if (!player.isCreative()) {
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
    }
}

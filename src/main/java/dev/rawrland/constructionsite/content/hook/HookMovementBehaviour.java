package dev.rawrland.constructionsite.content.hook;

import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.Vec3;

/**
 * Both hooks on Create's own moving contraptions: gantries, pulleys, pistons, bearings, carts
 * (owner, 28 November 2026: "it does not work on normal create constructs, like directly on a
 * gantry"). A moving block has no working block entity, so Create calls this every tick instead.
 *
 * <ul>
 *     <li><b>Signal:</b> the hook's own Redstone Link channel (the two items set in its cheek
 *     before the contraption moved), from any Redstone Link in range; or redstone moving along
 *     right next to it on the same contraption (a Redstone Block, a lever switched on). Redstone
 *     in the world does not reach a moving block.</li>
 *     <li><b>Holding:</b> the same catch zone and joint as a hook in a physics body
 *     ({@link HookHolds}), but the joint holds the load from a point in the world, which is moved
 *     to the hook's bowl every tick, turned with the contraption.</li>
 *     <li><b>Putting down:</b> what is held is kept in the block's data, so when the contraption is
 *     put down (a gantry stops) the placed hook holds on, and when it is picked up again the moving
 *     hook takes over (AutoHookBlockEntity re-attaches on its own).</li>
 *     <li><b>Latch:</b> the block on the contraption is changed to latched or open, so the bolt and
 *     the lamp (or the J-hook's latch) show it.</li>
 * </ul>
 */
public class HookMovementBehaviour implements MovementBehaviour {

    /** After a contraption starts (or loads) holding something, how many ticks to wait for the eye's body. */
    private static final int REATTACH_WAIT = 200;

    /** What one moving hook holds (kept as the movement context's temporary data). */
    private static final class Hold implements HookHolds.Holder {
        @Nullable
        GenericConstraintHandle joint;
        @Nullable
        UUID body;
        @Nullable
        BlockPos eye;
        int reattachTicks;
        boolean alive = true;
        /** Just let go: the dropped eye, until it is clear of the hook (the hook shows latched until then). */
        @Nullable
        UUID droppingBody;
        @Nullable
        BlockPos droppingEye;
        int droppingTicks;

        @Override
        public boolean holding() {
            return alive && joint != null && joint.isValid();
        }
    }

    @Override
    public void tick(MovementContext context) {
        if (!(context.world instanceof ServerLevel level) || !(context.state.getBlock() instanceof AutoHookBlock block)) {
            return;
        }
        Hold hold = hold(context);
        Direction facing = context.state.getValue(AutoHookBlock.FACING);
        Vec3 bowl = context.position.add(context.rotation.apply(new Vec3(0, AutoHookBlockEntity.BOWL_HEIGHT / 16.0 - 0.5, 0)));
        Vec3 hookX = context.rotation.apply(new Vec3(facing.getStepX(), 0, facing.getStepZ())).normalize();
        Vec3 up = context.rotation.apply(new Vec3(0, 1, 0)).normalize();
        boolean powered = channelStrength(context, level) > 0 || poweredOnContraption(context);
        if (hold.droppingBody != null && (++hold.droppingTicks > HookHolds.CLEAR_TICKS
            || HookHolds.clearOf(level, hold.droppingBody, hold.droppingEye, context.position))) {
            hold.droppingBody = null;
            hold.droppingEye = null;
            if (hold.body == null) {
                setLatched(context, false);
            }
        }

        if (hold.body != null) {
            if (!powered) {
                release(context, level, hold);
                sound(level, bowl, SoundEvents.IRON_TRAPDOOR_OPEN, 1.2F);
                return;
            }
            ServerSubLevel eyeBody = HookHolds.body(level, hold.body);
            boolean eyeThere = eyeBody != null && HookHolds.isEye(level, hold.eye);
            if (hold.joint == null || !hold.joint.isValid()) {
                hold.joint = null;
                if (eyeThere) {
                    hold.joint = HookHolds.addJoint(level, null, bowl, hookX, up, hookX, eyeBody, hold.eye, block.isHinged());
                    HookHolds.remember(hold.body, hold.eye, hold);
                    hold.reattachTicks = 0;
                } else if (++hold.reattachTicks > REATTACH_WAIT) {
                    release(context, level, hold);
                }
            } else if (!eyeThere) {
                release(context, level, hold);
            } else {
                // Follow the hook: the joint's world point moves with the contraption.
                hold.joint.setFrame1(new org.joml.Vector3d(bowl.x, bowl.y, bowl.z), HookHolds.frame(hookX, up));
                HookHolds.wake(level, eyeBody);
            }
        } else if (powered) {
            HookHolds.Found found = HookHolds.findEye(level, bowl, null, hold);
            if (found != null) {
                hold.droppingBody = null;
                hold.droppingEye = null;
                hold.body = found.body().getUniqueId();
                hold.eye = found.eye();
                hold.joint = HookHolds.addJoint(level, null, bowl, hookX, up, hookX, found.body(), found.eye(), block.isHinged());
                HookHolds.remember(hold.body, hold.eye, hold);
                saveHeld(context, hold);
                setLatched(context, true);
                sound(level, bowl, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.8F);
            }
        }
    }

    /**
     * The contraption is put down (or removed): the joint goes, the load is woken. What is held
     * stays in the block's data, so the placed hook takes it over.
     */
    @Override
    public void stopMoving(MovementContext context) {
        if (context.temporaryData instanceof Hold hold) {
            hold.alive = false;
            if (context.world instanceof ServerLevel level) {
                HookHolds.wake(level, HookHolds.body(level, hold.body));
            }
            dropJoint(hold);
            HookHolds.forget(hold.body, hold.eye, hold);
        }
    }

    @Override
    public void writeExtraData(MovementContext context) {
        if (context.temporaryData instanceof Hold hold) {
            saveHeld(context, hold);
        }
    }

    /** The hook's state for this contraption, read from the block's data the first time. */
    private static Hold hold(MovementContext context) {
        if (context.temporaryData instanceof Hold hold) {
            return hold;
        }
        Hold hold = new Hold();
        CompoundTag data = context.blockEntityData;
        if (data != null && data.hasUUID("EyeBody")) {
            hold.body = data.getUUID("EyeBody");
            hold.eye = NbtUtils.readBlockPos(data, "EyePos").orElse(null);
            if (hold.eye == null) {
                hold.body = null;
            }
        }
        context.temporaryData = hold;
        return hold;
    }

    private static void release(MovementContext context, ServerLevel level, Hold hold) {
        HookHolds.wake(level, HookHolds.body(level, hold.body));
        dropJoint(hold);
        HookHolds.forget(hold.body, hold.eye, hold);
        // Stay latched (top block only colliding) until the ring has fallen clear: a joint to the
        // world cannot turn the load's contacts with the hook off.
        hold.droppingBody = hold.body;
        hold.droppingEye = hold.eye;
        hold.droppingTicks = 0;
        hold.body = null;
        hold.eye = null;
        hold.reattachTicks = 0;
        saveHeld(context, hold);
    }

    private static void dropJoint(Hold hold) {
        if (hold.joint != null) {
            if (hold.joint.isValid()) {
                hold.joint.remove();
            }
            hold.joint = null;
        }
    }

    /** Writes what is held into the block's data (the keys AutoHookBlockEntity reads). */
    private static void saveHeld(MovementContext context, Hold hold) {
        CompoundTag data = context.blockEntityData;
        if (data == null) {
            return;
        }
        if (hold.body != null && hold.eye != null) {
            data.putUUID("EyeBody", hold.body);
            data.put("EyePos", NbtUtils.writeBlockPos(hold.eye));
        } else {
            data.remove("EyeBody");
            data.remove("EyePos");
        }
    }

    /** Shows the latch closed or open on the moving block (and in players' games). */
    private static void setLatched(MovementContext context, boolean latched) {
        BlockState state = context.state;
        if (!state.hasProperty(AutoHookBlock.LATCHED) || state.getValue(AutoHookBlock.LATCHED) == latched) {
            return;
        }
        BlockState changed = state.setValue(AutoHookBlock.LATCHED, latched);
        context.state = changed;
        if (context.contraption.entity != null) {
            context.contraption.entity.setBlock(context.localPos, new StructureBlockInfo(context.localPos, changed, context.blockEntityData));
        }
        // Latched, the hook's jaws (or J) stop colliding (AutoHookBlock#getCollisionShape), so the
        // held ring can swing in them: the contraption's collision shapes are made again.
        context.contraption.invalidateColliders();
    }

    /**
     * The strongest signal on the hook's channel from Redstone Links in range of where the hook is
     * now (0 if it has no channel). Asked every tick, as the hook moves.
     */
    private static int channelStrength(MovementContext context, ServerLevel level) {
        CompoundTag data = context.blockEntityData;
        if (data == null) {
            return 0;
        }
        ItemStack first = ItemStack.parseOptional(level.registryAccess(), data.getCompound("FrequencyFirst"));
        ItemStack last = ItemStack.parseOptional(level.registryAccess(), data.getCompound("FrequencyLast"));
        if (first.isEmpty() && last.isEmpty()) {
            return 0;
        }
        Couple<Frequency> key = Couple.create(Frequency.of(first), Frequency.of(last));
        Set<IRedstoneLinkable> network = com.simibubi.create.Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).get(key);
        if (network == null || network.isEmpty()) {
            return 0;
        }
        BlockPos here = BlockPos.containing(context.position);
        IRedstoneLinkable probe = new IRedstoneLinkable() {
            @Override
            public int getTransmittedStrength() {
                return 0;
            }

            @Override
            public void setReceivedStrength(int strength) {
            }

            @Override
            public boolean isListening() {
                return true;
            }

            @Override
            public boolean isAlive() {
                return true;
            }

            @Override
            public Couple<Frequency> getNetworkKey() {
                return key;
            }

            @Override
            public BlockPos getLocation() {
                return here;
            }
        };
        int strength = 0;
        for (IRedstoneLinkable link : network) {
            if (link.isAlive() && !link.isListening() && RedstoneLinkNetworkHandler.withinRange(probe, link)) {
                strength = Math.max(strength, link.getTransmittedStrength());
            }
        }
        return strength;
    }

    /**
     * Redstone moving along right next to the hook (owner, 28 November 2026): a Redstone Block, or
     * a lever or button switched on, on the same contraption. Redstone in the world does not reach
     * a moving block.
     */
    private static boolean poweredOnContraption(MovementContext context) {
        for (Direction side : Direction.values()) {
            StructureBlockInfo next = context.contraption.getBlocks().get(context.localPos.relative(side));
            if (next == null) {
                continue;
            }
            BlockState state = next.state();
            if (state.is(net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK)) {
                return true;
            }
            if (state.isSignalSource() && state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)) {
                return true;
            }
        }
        return false;
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1.0F, pitch);
    }
}

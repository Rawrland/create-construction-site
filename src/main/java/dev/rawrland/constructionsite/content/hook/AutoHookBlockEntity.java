package dev.rawrland.constructionsite.content.hook;

import dev.rawrland.constructionsite.content.tool.CopycatLook;
import dev.rawrland.constructionsite.content.tool.CopycatRules;
import dev.rawrland.constructionsite.content.tool.CopycatTool;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.utility.CreateLang;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBehavior;
import dev.simulated_team.simulated.content.blocks.rope.RopeStrandHolderBlockEntity;
import java.util.ArrayList;
import java.util.EnumSet;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * The Release Hook's and Crane Hook's block entity (add-auto-hook): what the hook holds, saved with
 * the world, where the rope and the eye attach, and the latching.
 *
 * <ul>
 *     <li><b>Rope end:</b> Simulated's rope behaviour, as on the bucket; the rope pulls from inside
 *     the block under the middle of the top ({@link #ROPE_HEIGHT}).</li>
 *     <li><b>Latching:</b> every server tick, a powered hook that holds nothing looks for a Lifting
 *     Eye on a physics body whose ring top is within {@link #CATCH_RADIUS} of the slot, from any
 *     direction and at any angle, and holds the first one found by a joint
 *     ({@link HookHolds#addJoint}). The hook may be in its own physics body (Sable calls
 *     {@link #sable$tick}) or a plain block in the world (owner, 28 November 2026: under a gantry
 *     or a frame), where the joint holds the load from a fixed point. On Create's moving
 *     contraptions {@link HookMovementBehaviour} does the same.</li>
 *     <li><b>Releasing:</b> the signal off removes the joint at once (no safety catch, owner
 *     22 November 2026). Breaking the hook or the eye removes it too. In a physics body the ring
 *     sits inside the hook's collision shape while held (the joint turns off contacts between the
 *     two bodies); so the load falls through the hook instead of being shoved out of it with a jolt
 *     (owner, 28 November 2026), a clearance joint that holds nothing keeps contacts off between
 *     the two until they are apart.</li>
 *     <li><b>Saving:</b> the held eye (its body's id and block) is saved; after loading, or after a
 *     contraption the hook rode on was put down, the joint is added again once both are there, as
 *     the Swivel Bearing does.</li>
 * </ul>
 * One eye per hook, one hook per eye. Eyes in the normal world are ignored (owner, 22 November 2026).
 */
public class AutoHookBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, RopeStrandHolderBlockEntity, HookHolds.Holder, CopycatTool {

    /**
     * Where the rope pulls on the hook, in pixels above the block's bottom: inside the block, under
     * the middle of the top, as Simulated's Rope Connector ties its rope inside its block (3 pixels
     * behind the middle). Until 29 November 2026 this was the top face itself (16): a hook with a
     * block on one side then span on the rope (owner's game test).
     */
    public static final double ROPE_HEIGHT = 12.0;
    /** Where the rope is drawn to: the top of the knot on the bar in the top's dent. */
    public static final double ROPE_VISUAL_HEIGHT = 16.5;
    /** Where the hook holds an eye: on top of the bolt's pin, in the slot, in pixels above the block's bottom. */
    public static final double BOWL_HEIGHT = 2.0;

    /** The physics body the held eye is on, or null when the hook holds nothing. */
    @Nullable
    protected UUID eyeBody;
    /** The held eye's block, in that body's plot. */
    @Nullable
    protected BlockPos eyePos;

    public AutoHookBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTO_HOOK.get(), pos, state);
    }

    // ----------------------------------------------- the copied look (copycat version)

    private final CopycatLook look = new CopycatLook();

    @Override
    public CopycatLook look() {
        return look;
    }

    @Override
    public List<? extends CopycatTool> lookMembers() {
        return List.of(this);
    }

    @Override
    public int lookSize() {
        return 1;
    }

    @Override
    public void lookChanged() {
        notifyUpdate();
    }

    /** The look for the block model, in the players' games. */
    @Override
    public net.neoforged.neoforge.client.model.data.ModelData getModelData() {
        if (look.state() == null) {
            return net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
        }
        return net.neoforged.neoforge.client.model.data.ModelData.builder()
            .with(dev.rawrland.constructionsite.client.CopycatPartsModel.LOOK, look.state()).build();
    }

    /**
     * The hook's own channel (owner, 28 November 2026): two items, as on a Redstone Link, shown
     * and set in the recess of one cheek ({@link HookLinkSlot}); the hook listens on it. (A channel
     * window was tried and dropped the same day: no window needed to pick it.) Set in addBehaviours, which runs before
     * the fields get their starting values: no initialisers on these two.
     */
    private LinkBehaviour link;
    /**
     * The strength last received on the hook's channel (0: off). Not saved; the channel sends it
     * again on load. Sent to players' games, so the goggles show the signal.
     */
    private int linkSignal;

    /**
     * The plug-in parts of this block entity: the channel receiver (Create's Redstone Link part)
     * and the rope end (Simulated's).
     */
    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        link = LinkBehaviour.receiver(this, ValueBoxTransform.Dual.makeSlots(HookLinkSlot::new), this::receiveLinkSignal);
        behaviours.add(link);
        ropeHolder = new RopeStrandHolderBehavior(this);
        behaviours.add(ropeHolder);
    }

    /** Server: the hook's channel changed strength. */
    private void receiveLinkSignal(int strength) {
        if (strength == linkSignal) {
            return;
        }
        linkSignal = strength;
        if (level != null && !level.isClientSide) {
            sendData();
        }
    }

    /**
     * True while the hook gets a signal: redstone right next to it (a lever, a Redstone Link on its
     * body) or any Redstone Link sending on the hook's own channel. Catches and holds while true.
     */
    public boolean isPowered() {
        return level != null && (linkSignal > 0 || level.hasNeighborSignal(getBlockPos()));
    }

    /**
     * Client only, for the Crane Hook's drawing: the angle the hook part under the swivel collar was
     * last drawn at, about the vertical (radians, NaN until drawn once). The renderer keeps the part
     * turning smoothly from it (CraneHookRenderer).
     */
    public float drawnSwivel = Float.NaN;

    /** The physics body the held eye is on (null: holds nothing). Synced to the client for drawing. */
    @Nullable
    public UUID heldBody() {
        return eyeBody;
    }

    /** The held eye's block in its body's plot (null: holds nothing). Synced to the client for drawing. */
    @Nullable
    public BlockPos heldBlock() {
        return eyePos;
    }

    /** True while the hook holds an eye (also just after loading, before the joint is back). */
    public boolean holdsEye() {
        return eyeBody != null && eyePos != null;
    }

    /** Where the rope pulls (ROPE_HEIGHT). Simulated asks this (RopeStrandHolderBlockEntity). */
    public Vec3 getAttachmentPoint(BlockPos pos, BlockState state) {
        return pos.getCenter().add(0, ROPE_HEIGHT / 16.0 - 0.5, 0);
    }

    /** Where the rope is drawn to: the knot on top (ROPE_VISUAL_HEIGHT). Simulated asks this too. */
    public Vec3 getVisualAttachmentPoint(BlockPos pos, BlockState state) {
        return pos.getCenter().add(0, ROPE_VISUAL_HEIGHT / 16.0 - 0.5, 0);
    }

    /** Where the hook holds an eye, in the coordinates of the level it is in (on a body: its plot). */
    public Vec3 bowlPoint() {
        return getBlockPos().getCenter().add(0, BOWL_HEIGHT / 16.0 - 0.5, 0);
    }

    private static final String GOGGLES = "gui.goggles.create_construction_site.auto_hook.";

    /**
     * Shown to a player wearing Create's goggles: whether the latch holds a load, and whether the
     * hook gets a redstone signal (the hook only catches and holds an eye while it does).
     */
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        BlockState state = getBlockState();
        boolean latched = state.hasProperty(AutoHookBlock.LATCHED) && state.getValue(AutoHookBlock.LATCHED);
        boolean powered = isPowered();
        CreateLang.builder().add(Component.translatable(state.getBlock().getDescriptionId()).append(":"))
            .style(ChatFormatting.WHITE).forGoggles(tooltip);
        CreateLang.builder().add(Component.translatable(GOGGLES + (latched ? "latched" : "open")))
            .style(latched ? ChatFormatting.GOLD : ChatFormatting.GRAY).forGoggles(tooltip);
        CreateLang.builder().add(Component.translatable(GOGGLES + (powered ? "signal" : "no_signal")))
            .style(powered ? ChatFormatting.RED : ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return true;
    }

    /**
     * How close the eye's ring top has to come to the slot to be caught, in blocks: from any
     * direction, from below, diagonally or from the side (owner, 28 November 2026: "make it
     * easier"). The joint then pulls the ring into the slot.
     */
    public static final double CATCH_RADIUS = 1.0;

    /** True if a point (in the coordinates of the level the hook is in, so on a body: its plot) is close enough to catch. */
    public boolean inCatchZone(Vec3 point) {
        return point.distanceTo(bowlPoint()) <= CATCH_RADIUS;
    }

    /** Remembers the held eye (null, null: holds nothing), saves it and shows the latch. */
    protected void setHeld(@Nullable UUID body, @Nullable BlockPos pos) {
        eyeBody = body;
        eyePos = pos;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            boolean latched = holdsEye();
            if (state.hasProperty(AutoHookBlock.LATCHED) && state.getValue(AutoHookBlock.LATCHED) != latched) {
                level.setBlock(getBlockPos(), state.setValue(AutoHookBlock.LATCHED, latched), 3);
            }
            // Players' games need the held eye too: the Crane Hook's hook part turns with it.
            sendData();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket) {
            tag.putInt("LinkSignal", linkSignal);
        }
        if (holdsEye()) {
            tag.putUUID("EyeBody", eyeBody);
            tag.put("EyePos", NbtUtils.writeBlockPos(eyePos));
        }
        look.write(tag, registries);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) {
            linkSignal = tag.getInt("LinkSignal");
        }
        if (tag.hasUUID("EyeBody")) {
            eyeBody = tag.getUUID("EyeBody");
            eyePos = NbtUtils.readBlockPos(tag, "EyePos").orElse(null);
        } else {
            eyeBody = null;
            eyePos = null;
        }
        BlockState shown = look.state();
        look.read(tag, registries);
        if (shown != look.state()) {
            CopycatRules.redraw(this);
        }
    }

    // ------------------------------------------------------------------ latching

    /**
     * After letting go, contacts between hook and load stay off until their blocks' middles are
     * this far apart in the world (blocks): two blocks cannot touch beyond that (their corners are
     * at most 0.87 from the middle), with a little to spare.
     */
    private static final double CLEAR_DISTANCE = 1.9;
    /** ... or at most this many ticks (20 s), in case the load stays caught on the hook. */
    private static final int CLEAR_TICKS = 400;
    /** After loading, how many ticks to wait for the eye's body before letting go. */
    private static final int REATTACH_WAIT = 200;

    /** Set in addBehaviours, which runs before the fields get their starting values: no initialiser. */
    private RopeStrandHolderBehavior ropeHolder;
    @Nullable
    private GenericConstraintHandle joint;
    private int reattachTicks;
    /**
     * Just let go (hook in a physics body only): a joint between hook and load that locks no axis,
     * only there to keep contacts off between them while the ring drops out of the hook (null:
     * none). Not saved: after loading, the two are apart or touch as normal.
     */
    @Nullable
    private GenericConstraintHandle clearance;
    @Nullable
    private java.util.UUID clearanceBody;
    @Nullable
    private BlockPos clearanceEye;
    private int clearanceTicks;
    /**
     * A plain block in the world that just let go: the eye it dropped, until it is clear of the
     * hook; the hook shows latched (colliding only with its top block) until then (null: none).
     */
    @Nullable
    private java.util.UUID droppingBody;
    @Nullable
    private BlockPos droppingEye;
    private int droppingTicks;

    @Override
    public RopeStrandHolderBehavior getBehavior() {
        return ropeHolder;
    }

    /**
     * True while a rope is tied to this hook, so the renderer draws the rope knot on the bar in the
     * top (owner, 29 November 2026). As Simulated's Rope Connector does it: a rope is attached, or a
     * Ponder scene shows one (renderAttached on a virtual block entity).
     */
    public boolean showsRopeKnot() {
        return ropeHolder != null && (ropeHolder.isAttached() || (isVirtual() && ropeHolder.renderAttached));
    }

    @Override
    public boolean holding() {
        return !isRemoved() && joint != null && joint.isValid();
    }

    // ------------------------------------------------------------------ every tick

    /** In a physics body: Sable calls this every server tick. */
    @Override
    public void sable$tick(ServerSubLevel own) {
        if (!(level instanceof ServerLevel serverLevel) || isRemoved() || Sable.HELPER.getContaining(this) != own) {
            return;
        }
        serverTick(serverLevel, own);
    }

    /** A plain block in the world: the block entity's own tick. */
    @Override
    public void tick() {
        super.tick();
        if (level instanceof ServerLevel serverLevel && !isRemoved() && Sable.HELPER.getContaining(this) == null) {
            serverTick(serverLevel, null);
        }
    }

    /** Catching, holding and letting go; own is the hook's physics body, or null in the world. */
    private void serverTick(ServerLevel serverLevel, @Nullable ServerSubLevel own) {
        if (joint != null && !joint.isValid()) {
            joint = null;
        }
        tickClearance(serverLevel, own);
        tickDropping(serverLevel);
        if (!holdsEye() && droppingBody == null && getBlockState().getValue(AutoHookBlock.LATCHED)) {
            // Shown latched with nothing held (put down by a contraption while its ring was still
            // falling clear): show it open.
            setHeld(null, null);
        }
        boolean powered = isPowered();
        if (holdsEye()) {
            if (!powered) {
                release();
                sound(serverLevel, own, SoundEvents.IRON_TRAPDOOR_OPEN, 1.2F);
                return;
            }
            ServerSubLevel eyeBodyLevel = HookHolds.body(serverLevel, eyeBody);
            boolean eyeThere = eyeBodyLevel != null && HookHolds.isEye(serverLevel, eyePos);
            if (joint == null) {
                // Just loaded, or put down by a contraption: add the joint again once the eye's body is there.
                if (eyeThere) {
                    attach(serverLevel, own, eyeBodyLevel);
                } else if (++reattachTicks > REATTACH_WAIT) {
                    release();
                }
            } else if (!eyeThere) {
                release();
            } else {
                // Keep hook and load awake while held (owner's game test, 28 November 2026: a load
                // stayed hanging crooked). The physics puts a body to sleep once it moves only very
                // little, and the damped alignment spring turns a load back slowly enough for that:
                // asleep, it stays frozen at a slant until something knocks it.
                wakeBoth();
            }
        } else if (powered) {
            HookHolds.Found found = HookHolds.findEye(serverLevel, toWorld(own, bowlPoint()), own, this);
            if (found != null) {
                droppingBody = null;
                droppingEye = null;
                setHeld(found.body().getUniqueId(), found.eye());
                attach(serverLevel, own, found.body());
                sound(serverLevel, own, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.8F);
            }
        }
    }

    /** Adds the joint between the slot (or bowl) and the held eye's ring top. */
    private void attach(ServerLevel serverLevel, @Nullable ServerSubLevel own, ServerSubLevel eyeBodyLevel) {
        dropClearance();
        Direction facing = getBlockState().getValue(AutoHookBlock.FACING);
        Vec3 hookX = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        Vec3 bowl = bowlPoint();
        Vec3 hookXWorld = own != null ? HookHolds.direction(own, bowl, hookX) : hookX;
        boolean hinged = !(getBlockState().getBlock() instanceof AutoHookBlock hook) || hook.isHinged();
        joint = HookHolds.addJoint(serverLevel, own, bowl, hookX, new Vec3(0, 1, 0), hookXWorld, eyeBodyLevel, eyePos, hinged);
        reattachTicks = 0;
        HookHolds.remember(eyeBody, eyePos, this);
    }

    /**
     * Lets go: removes the joint and forgets the eye; the latch shows open. Both bodies are woken
     * first (owner, 28 November 2026: "if the redstone is gone the thing should just drop"): a
     * body that has hung still for a moment is put to sleep by the physics, and removing the joint
     * alone does not wake it, so the load would stay floating where it was.
     */
    private void release() {
        wakeBoth();
        if (joint != null && joint.isValid() && level instanceof ServerLevel serverLevel
            && Sable.HELPER.getContaining(this) instanceof ServerSubLevel own) {
            ServerSubLevel load = HookHolds.body(serverLevel, eyeBody);
            if (load != null) {
                startClearance(serverLevel, own, load);
            }
        }
        boolean inWorld = Sable.HELPER.getContaining(this) == null;
        dropJoint();
        HookHolds.forget(eyeBody, eyePos, this);
        reattachTicks = 0;
        if (inWorld && level != null && !level.isClientSide && holdsEye()) {
            // A plain block: no contacts-off joint to the world is possible, so stay latched (top
            // block only colliding) until the ring has fallen clear (tickDropping).
            droppingBody = eyeBody;
            droppingEye = eyePos;
            droppingTicks = 0;
            eyeBody = null;
            eyePos = null;
            setChanged();
            sendData();
            return;
        }
        setHeld(null, null);
    }

    /** Shows the latch open once the dropped eye is clear of the hook (or after CLEAR_TICKS). */
    private void tickDropping(ServerLevel serverLevel) {
        if (droppingBody == null) {
            return;
        }
        if (++droppingTicks > HookHolds.CLEAR_TICKS
            || HookHolds.clearOf(serverLevel, droppingBody, droppingEye, getBlockPos().getCenter())) {
            droppingBody = null;
            droppingEye = null;
            if (!holdsEye()) {
                setHeld(null, null);
            }
        }
    }

    /**
     * Adds the joint that only keeps contacts off between hook and load (no axis locked, so the
     * load falls freely), until {@link #tickClearance} sees them apart. Only between two bodies.
     */
    private void startClearance(ServerLevel serverLevel, ServerSubLevel own, ServerSubLevel load) {
        dropClearance();
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(serverLevel).physicsSystem().getPipeline();
        Vec3 bowl = bowlPoint();
        Vec3 eye = eyePos.getCenter();
        clearance = pipeline.addConstraint(own, load, new GenericConstraintConfiguration(
            new Vector3d(bowl.x, bowl.y, bowl.z), new Vector3d(eye.x, eye.y, eye.z), new Quaterniond(), new Quaterniond(),
            EnumSet.noneOf(ConstraintJointAxis.class)));
        if (clearance != null) {
            clearance.setContactsEnabled(false);
            clearanceBody = eyeBody;
            clearanceEye = eyePos;
            clearanceTicks = 0;
        }
    }

    /** Ends the contacts-off joint once hook and load are apart (or the load is gone, or after CLEAR_TICKS). */
    private void tickClearance(ServerLevel serverLevel, @Nullable ServerSubLevel own) {
        if (clearance == null) {
            return;
        }
        SubLevel load = clearanceBody != null ? SubLevelContainer.getContainer(serverLevel).getSubLevel(clearanceBody) : null;
        boolean apart = true;
        if (own != null && clearance.isValid() && load != null && !load.isRemoved() && ++clearanceTicks <= CLEAR_TICKS) {
            Vec3 hookAt = own.logicalPose().transformPosition(getBlockPos().getCenter());
            Vec3 eyeAt = load.logicalPose().transformPosition(clearanceEye.getCenter());
            apart = hookAt.distanceTo(eyeAt) > CLEAR_DISTANCE;
        }
        if (apart) {
            dropClearance();
        }
    }

    private void dropClearance() {
        if (clearance != null && clearance.isValid()) {
            clearance.remove();
        }
        clearance = null;
        clearanceBody = null;
        clearanceEye = null;
        clearanceTicks = 0;
    }

    /** Wakes the hook's body and the held load's body, so they fall or swing right away. */
    private void wakeBoth() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (Sable.HELPER.getContaining(this) instanceof ServerSubLevel own) {
            HookHolds.wake(serverLevel, own);
        }
        HookHolds.wake(serverLevel, HookHolds.body(serverLevel, eyeBody));
    }

    private void dropJoint() {
        if (joint != null) {
            if (joint.isValid()) {
                joint.remove();
            }
            joint = null;
        }
    }

    /** Broken (or taken into a contraption, which keeps a copy of what is held): let go here. */
    @Override
    public void remove() {
        super.remove();
        wakeBoth();
        dropJoint();
        dropClearance();
        HookHolds.forget(eyeBody, eyePos, this);
        eyeBody = null;
        eyePos = null;
    }

    /** Unloaded (or broken): the joint goes, what is held stays saved and comes back on load. */
    @Override
    public void invalidate() {
        super.invalidate();
        dropJoint();
        dropClearance();
    }

    // ------------------------------------------------------------------ helpers

    /** A point of the hook's level (on a body: its plot) in the world. */
    private static Vec3 toWorld(@Nullable ServerSubLevel own, Vec3 point) {
        return own != null ? own.logicalPose().transformPosition(point) : point;
    }

    /**
     * A sound at the hook, where players hear it: the hook's place in the world (in a body its
     * block sits far away in the body's plot). A clank on latching, a lighter click on letting go.
     */
    private void sound(ServerLevel serverLevel, @Nullable ServerSubLevel own, SoundEvent sound, float pitch) {
        Vec3 at = toWorld(own, getBlockPos().getCenter());
        serverLevel.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1.0F, pitch);
    }

    /** Keeps the held load's body loaded with the hook's, as a joint needs both. */
    @Override
    public Iterable<SubLevel> sable$getLoadingDependencies() {
        return eyeDependency();
    }

    @Override
    public Iterable<SubLevel> sable$getConnectionDependencies() {
        List<SubLevel> all = new ArrayList<>();
        RopeStrandHolderBlockEntity.super.sable$getConnectionDependencies().forEach(all::add);
        eyeDependency().forEach(all::add);
        return all;
    }

    private List<SubLevel> eyeDependency() {
        if (level instanceof ServerLevel serverLevel && eyeBody != null) {
            SubLevel body = SubLevelContainer.getContainer(serverLevel).getSubLevel(eyeBody);
            if (body != null) {
                return List.of(body);
            }
        }
        return List.of();
    }
}

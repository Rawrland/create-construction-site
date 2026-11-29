package dev.rawrland.constructionsite.content.hook;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * What both kinds of hook holder share (add-auto-hook): a hook block in a physics body, in the
 * normal world, or on one of Create's moving contraptions (owner, 28 November 2026: "it does not
 * work on normal create constructs, like directly on a gantry"). Finding a Lifting Eye near the
 * hook, the joint that holds it, and which eye is held by whom.
 *
 * Positions and directions of the hook side are given in the coordinates of the hook's own body:
 * its plot when the hook is in a physics body, the world otherwise. A joint to "no body" holds the
 * load from a fixed point in the world; a contraption moves that point every tick.
 */
public final class HookHolds {

    /** Something that holds an eye: a hook block entity, or a hook on a moving contraption. */
    public interface Holder {
        /** False once the holder is gone (broken, unloaded, disassembled), so the eye is free again. */
        boolean holding();
    }

    /** The soft spring that turns a crooked load into line with the Release Hook's pin (per unit of the load's inertia). */
    private static final double ALIGN_STIFFNESS = 200.0;
    private static final double ALIGN_DAMPING = 30.0;

    /** Which holder holds which eye (body id and block), on this server, so an eye is held only once. */
    private static final Map<String, Holder> HELD = new HashMap<>();

    private HookHolds() {
    }

    /** An eye found near a hook: its body and its block in that body's plot. */
    public record Found(ServerSubLevel body, BlockPos eye) {
    }

    /**
     * Looks for a free Lifting Eye on a physics body whose ring top is within
     * {@link AutoHookBlockEntity#CATCH_RADIUS} of the hook's bowl (in the world), from any direction
     * and at any angle. Eyes on the hook's own body and in the normal world are ignored.
     */
    @Nullable
    public static Found findEye(ServerLevel level, Vec3 bowlWorld, @Nullable SubLevel own, Holder me) {
        BoundingBox3d around = new BoundingBox3d(bowlWorld.subtract(2, 2, 2), bowlWorld.add(2, 2, 2));
        for (SubLevel body : Sable.HELPER.getAllIntersecting(level, around)) {
            if (body == own || !(body instanceof ServerSubLevel other) || body.isRemoved()) {
                continue;
            }
            BlockPos near = BlockPos.containing(body.logicalPose().transformPositionInverse(bowlWorld));
            for (BlockPos at : BlockPos.betweenClosed(near.offset(-2, -2, -2), near.offset(2, 2, 2))) {
                if (!level.isLoaded(at)) {
                    continue;
                }
                BlockState state = level.getBlockState(at);
                if (!(state.getBlock() instanceof LiftingEyeBlock)) {
                    continue;
                }
                Vec3 ring = body.logicalPose().transformPosition(LiftingEyeBlock.contactPoint(at, state));
                if (ring.distanceTo(bowlWorld) > AutoHookBlockEntity.CATCH_RADIUS || heldByOther(other.getUniqueId(), at, me)) {
                    continue;
                }
                return new Found(other, at.immutable());
            }
        }
        return null;
    }

    /**
     * Adds the joint between the hook's bowl and the eye's ring top, with the three straight axes
     * locked so the load hangs from one point. Release Hook (hinged): the load swings freely about
     * the bolt's pin, and a crooked ring is turned into line with the pin by a soft spring on the
     * other two turning axes. Crane Hook: a free ball joint, the load swings any way and turns
     * freely, as on Simulated's Rope Connector.
     *
     * No limits on how far the load swings (until 29 November 2026 60 degrees either way): with
     * weight on one side the load must tip further than that to hang with its weight under the
     * hook, the limit then held it up with a hard stop, and on a rope the hook and load span
     * round (owner's game test, 29 November 2026: "if i add weight not to the bottom, but to one
     * side it spins", the Rope Connector "applies gravity as expected").
     *
     * @param own      the hook's body, or null: the hook is in the world or on a contraption (the
     *                 joint then holds from a point in the world, given in world coordinates)
     * @param bowl     the bowl, in own's coordinates
     * @param hookX    the way the hook faces (the bolt's pin runs that way), in own's coordinates
     * @param up       the hook's up, in own's coordinates
     * @param hookXWorld the way the hook faces, in the world (to turn the ring's frame the same way)
     */
    @Nullable
    public static GenericConstraintHandle addJoint(ServerLevel level, @Nullable ServerSubLevel own, Vec3 bowl, Vec3 hookX,
                                                   Vec3 up, Vec3 hookXWorld, ServerSubLevel eyeBody, BlockPos eyePos,
                                                   boolean hinged) {
        PhysicsPipeline pipeline = SubLevelContainer.getContainer(level).physicsSystem().getPipeline();
        BlockState eyeState = level.getBlockState(eyePos);
        Vec3 ring = LiftingEyeBlock.contactPoint(eyePos, eyeState);
        Direction out = LiftingEyeBlock.outward(eyeState);
        Vec3 outward = new Vec3(out.getStepX(), out.getStepY(), out.getStepZ());
        Quaterniond hookFrame = frame(hookX, up);
        Quaterniond eyeFrame;
        if (hinged) {
            Vec3 eyeX = LiftingEyeBlock.openingAxis(eyeState);
            if (hookXWorld.dot(direction(eyeBody, eyePos.getCenter(), eyeX)) < 0) {
                eyeX = eyeX.scale(-1);
            }
            eyeFrame = frame(eyeX, outward);
        } else {
            eyeFrame = new Quaterniond().rotationTo(0, 1, 0, outward.x, outward.y, outward.z);
        }
        GenericConstraintHandle joint = pipeline.addConstraint(own, eyeBody, new GenericConstraintConfiguration(
            new Vector3d(bowl.x, bowl.y, bowl.z), new Vector3d(ring.x, ring.y, ring.z), hookFrame, eyeFrame,
            EnumSet.of(ConstraintJointAxis.LINEAR_X, ConstraintJointAxis.LINEAR_Y, ConstraintJointAxis.LINEAR_Z)));
        if (joint == null) {
            return null;
        }
        if (hinged) {
            double twist = ALIGN_STIFFNESS * inertia(eyeBody, eyeFrame, new Vector3d(0, 1, 0));
            double tip = ALIGN_STIFFNESS * inertia(eyeBody, eyeFrame, new Vector3d(0, 0, 1));
            joint.setMotor(ConstraintJointAxis.ANGULAR_Y, 0.0, twist, twist * ALIGN_DAMPING / ALIGN_STIFFNESS, false, 0.0);
            joint.setMotor(ConstraintJointAxis.ANGULAR_Z, 0.0, tip, tip * ALIGN_DAMPING / ALIGN_STIFFNESS, false, 0.0);
        }
        if (own != null) {
            // Between two bodies: hook and load need not collide, so the ring sits in the slot or
            // the bowl without rubbing. (Not for a joint
            // to the world: that would turn off the load's contacts with the whole world.)
            joint.setContactsEnabled(false);
        }
        return joint;
    }

    /** A joint frame from its x and y axes (at right angles), z = x cross y. */
    public static Quaterniond frame(Vec3 x, Vec3 y) {
        Vec3 z = x.cross(y);
        return new org.joml.Matrix3d(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z).getNormalizedRotation(new Quaterniond());
    }

    /** The load's moment of inertia about one of the eye frame's axes (at least 10, as the Swivel Bearing takes it). */
    private static double inertia(ServerSubLevel body, Quaterniond frame, Vector3d frameAxis) {
        Vector3d axis = frame.transform(new Vector3d(frameAxis));
        org.joml.Matrix3dc tensor = body.getMassTracker() != null ? body.getMassTracker().getInertiaTensor() : null;
        if (tensor == null) {
            return 10.0;
        }
        return Math.max(10.0, tensor.transform(new Vector3d(axis)).dot(axis));
    }

    /** A direction in a body's own coordinates (at a point of it), turned into the world. */
    public static Vec3 direction(SubLevel body, Vec3 at, Vec3 dir) {
        return body.logicalPose().transformPosition(at.add(dir)).subtract(body.logicalPose().transformPosition(at)).normalize();
    }

    /** The eye's body, or null if it is not loaded (or gone). */
    @Nullable
    public static ServerSubLevel body(ServerLevel level, @Nullable UUID id) {
        if (id == null) {
            return null;
        }
        SubLevel body = SubLevelContainer.getContainer(level).getSubLevel(id);
        return body instanceof ServerSubLevel server && !server.isRemoved() ? server : null;
    }

    /**
     * After a hook in the world or on a contraption lets go, it shows latched (and keeps colliding
     * only with its top block) until the eye is this far from it, or for at most CLEAR_TICKS: so the
     * ring falls out of the jaws or the J instead of being shoved out by them (owner's game test,
     * 28 November 2026). Between two bodies a contacts-off joint does this instead.
     */
    public static final double CLEAR_DISTANCE = 1.9;
    public static final int CLEAR_TICKS = 40;

    /** True once the eye's block is clear of the hook (at hookWorld), or its body is gone. */
    public static boolean clearOf(ServerLevel level, @Nullable UUID body, @Nullable BlockPos eye, Vec3 hookWorld) {
        ServerSubLevel load = body(level, body);
        if (load == null || eye == null) {
            return true;
        }
        return load.logicalPose().transformPosition(eye.getCenter()).distanceTo(hookWorld) > CLEAR_DISTANCE;
    }

    public static boolean isEye(ServerLevel level, @Nullable BlockPos pos) {
        return pos != null && level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof LiftingEyeBlock;
    }

    /** Wakes a body (the physics puts still bodies to sleep; asleep they neither fall nor swing). */
    public static void wake(ServerLevel level, @Nullable ServerSubLevel body) {
        if (body != null && !body.isRemoved()) {
            SubLevelContainer.getContainer(level).physicsSystem().getPipeline().wakeUp(body);
        }
    }

    public static void remember(UUID body, BlockPos eye, Holder holder) {
        HELD.put(key(body, eye), holder);
    }

    public static void forget(@Nullable UUID body, @Nullable BlockPos eye, Holder holder) {
        if (body != null && eye != null) {
            HELD.remove(key(body, eye), holder);
        }
    }

    private static boolean heldByOther(UUID body, BlockPos eye, Holder me) {
        Holder holder = HELD.get(key(body, eye));
        return holder != null && holder != me && holder.holding();
    }

    private static String key(UUID body, BlockPos pos) {
        return body + "@" + pos.asLong();
    }
}

package dev.rawrland.constructionsite.client.ponder;

import dev.rawrland.constructionsite.content.hook.AutoHookBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.simulated_team.simulated.content.blocks.rope.rope_connector.RopeConnectorBlockEntity;
import dev.simulated_team.simulated.ponder.elements.rope.RopeStrandElement;
import dev.simulated_team.simulated.ponder.instructions.CreateRopeStrandInstruction;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The Release Hook's Ponder scene (add-auto-hook): lowering onto an eye, latching by redstone,
 * lifting, setting down and letting go. Structure file auto_hook/lifting, written by
 * tools/ponder/generate_schematics.py:
 * a beam of andesite casings overhead (y 7, x 3..5, z 4; no pillar, it hid the hook) with a Rope Connector
 * hanging under its end at x 5, y 6, z 4; the hook at x 5, y 4, z 4, mouth to the east, with a
 * Redstone Link on its north side (no longer shown: the hook has its own channel); a polished iron plating at x 5, y 1, z 4 with a Lifting Eye on
 * top; a Redstone Link and a lever on the ground at x 2..3, y 1, z 6.
 *
 * Scripted: nothing is simulated, the hook and the load are sections moved by the script and the
 * rope is Simulated's Ponder rope.
 */
public final class HookScenes {

    private static final int MOVE = 30;

    private HookScenes() {
    }

    public static void lifting(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("auto_hook_lifting", "Hooks on a Rope");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.9F);
        scene.showBasePlate();
        scene.idle(5);

        BlockPos hookPos = util.grid().at(5, 4, 4);
        BlockPos connector = util.grid().at(5, 6, 4);
        BlockPos eyePos = util.grid().at(5, 2, 4);
        BlockPos lever = util.grid().at(3, 1, 6);
        BlockPos groundLink = util.grid().at(2, 1, 6);

        // Only the crane's beam overhead (owner, 28 November 2026: the pillar hid what matters).
        scene.world().showSection(util.select().fromTo(3, 7, 4, 5, 7, 4),
            Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(connector), Direction.DOWN);
        scene.idle(10);

        // The hook, on its rope.
        ElementLink<WorldSectionElement> hook =
            scene.world().showIndependentSection(util.select().position(hookPos), Direction.DOWN);
        Vec3 ropeTop = util.vector().centerOf(connector).add(0, 4.0 / 16.0, 0);
        Vec3 hookTop = util.vector().topOf(hookPos);
        RopeStrandElement rope = new RopeStrandElement(ropeTop, hookTop, 2, 0.05, 1);
        scene.addInstruction(new CreateRopeStrandInstruction(rope));
        scene.world().modifyBlockEntity(connector, RopeConnectorBlockEntity.class,
            be -> be.getRopeHolder().renderAttached = true);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("A hook can also hang on a Create Aeronautics rope, tied to its flat top with a Rope Coupling")
            .pointAt(hookTop)
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
            .text("Build it into its own physics body with a weight block or two and the Physics Assembler")
            .pointAt(util.vector().centerOf(hookPos))
            .placeNearTarget();
        scene.idle(100);

        // The load and its eye.
        ElementLink<WorldSectionElement> load =
            scene.world().showIndependentSection(util.select().fromTo(5, 1, 4, 5, 2, 4), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("A Lifting Eye marks where a load is lifted. Place it before the load is assembled")
            .pointAt(util.vector().centerOf(eyePos))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Lowered without a signal: the hook does not catch.
        double down = 1.5;
        scene.world().moveSection(hook, util.vector().of(0, -down, 0), MOVE);
        rope.modify(MOVE).setEnd(hookTop.add(0, -down, 0)).start(scene);
        scene.idle(MOVE + 5);
        scene.overlay().showText(80)
            .text("Without a redstone signal, the hook passes eyes by")
            .pointAt(util.vector().centerOf(eyePos))
            .placeNearTarget();
        scene.idle(90);

        // A lever on a Redstone Link on the hook's channel (set in the next scene's way).
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        setChannel(scene, util, hookPos, gold, iron);
        setChannel(scene, util, groundLink, gold, iron);
        scene.world().showSection(util.select().fromTo(2, 1, 6, 3, 1, 6), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("Give it a signal on its channel, for example from a Redstone Link in the crane's cab")
            .pointAt(util.vector().centerOf(groundLink))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Signal on: the latch closes.
        signal(scene, util, lever, groundLink, true);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, true), false);
        scene.idle(10);
        scene.overlay().showText(90)
            .text("While it gets a signal, a bolt shoots through an eye that reaches the hook's slot")
            .pointAt(util.vector().centerOf(eyePos).add(0, 0.5, 0))
            .placeNearTarget();
        scene.idle(100);

        // Lifting.
        double up = 2.5;
        scene.world().moveSection(hook, util.vector().of(0, up, 0), MOVE * 2);
        scene.world().moveSection(load, util.vector().of(0, up, 0), MOVE * 2);
        rope.modify(MOVE * 2).setEnd(hookTop.add(0, up - down, 0)).start(scene);
        scene.idle(MOVE * 2 + 5);
        scene.overlay().showText(90)
            .text("The load hangs from one point, so it can swing and turn under the hook")
            .pointAt(util.vector().centerOf(eyePos).add(0, up, 0))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Set down again and let go.
        scene.world().moveSection(hook, util.vector().of(0, -up, 0), MOVE * 2);
        scene.world().moveSection(load, util.vector().of(0, -up, 0), MOVE * 2);
        rope.modify(MOVE * 2).setEnd(hookTop.add(0, -down, 0)).start(scene);
        scene.idle(MOVE * 2 + 5);
        signal(scene, util, lever, groundLink, false);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, false), false);
        scene.idle(10);
        scene.world().moveSection(hook, util.vector().of(0, down, 0), MOVE);
        rope.modify(MOVE).setEnd(hookTop).start(scene);
        scene.idle(MOVE + 5);
        scene.overlay().showText(90)
            .text("When the signal goes off, the bolt pulls back and the load drops, wherever it is")
            .pointAt(util.vector().centerOf(eyePos))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /**
     * The two hooks, then one at work on a Gantry (owner, 28 November 2026). Structure
     * auto_hook/hooks (generate_schematics.py, hook_hooks): a Release Hook and a Crane Hook shown
     * side by side at x 3 and 5, y 2, z 4; a Gantry Shaft along x at y 6, z 4 (x 1..7) with a
     * carriage at x 2, y 5 and a Release Hook under it at x 2, y 4 facing east; a load (a casing
     * with Polished Iron Plating and a Lifting Eye on top) at x 6, y 1..3; a Redstone Block at
     * x 6, y 4, z 3, shown beside the hook once the gantry has brought it over the load.
     */
    public static void hooks(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("auto_hook_hooks", "Release Hook and Crane Hook");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.9F);
        scene.showBasePlate();
        scene.idle(5);

        BlockPos release = util.grid().at(3, 2, 4);
        BlockPos crane = util.grid().at(5, 2, 4);
        ElementLink<WorldSectionElement> pair =
            scene.world().showIndependentSection(util.select().position(release).add(util.select().position(crane)), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("The Release Hook shoots a bolt through a Lifting Eye's ring; the load swings only about the bolt, like a door on its hinge")
            .pointAt(util.vector().centerOf(release))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
            .text("The Crane Hook is the classic hook with a latch: the load swings any way and turns freely")
            .pointAt(util.vector().centerOf(crane))
            .placeNearTarget();
        scene.idle(100);
        scene.world().hideIndependentSection(pair, Direction.UP);
        scene.idle(15);

        // The gantry with a hook, a load with an eye, a lever on a Redstone Link.
        Selection shaft = util.select().fromTo(1, 6, 4, 7, 6, 4);
        BlockPos carriage = util.grid().at(2, 5, 4);
        BlockPos hookPos = util.grid().at(2, 4, 4);
        BlockPos eyePos = util.grid().at(6, 3, 4);
        BlockPos redstone = util.grid().at(6, 4, 3);
        scene.world().showSection(shaft, Direction.DOWN);
        scene.idle(5);
        ElementLink<WorldSectionElement> gantry =
            scene.world().showIndependentSection(util.select().position(carriage), Direction.DOWN);
        scene.world().showSectionAndMerge(util.select().position(hookPos), Direction.DOWN, gantry);
        scene.idle(10);
        scene.world().showSection(util.select().position(6, 1, 4), Direction.DOWN);
        ElementLink<WorldSectionElement> load =
            scene.world().showIndependentSection(util.select().fromTo(6, 2, 4, 6, 3, 4), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("Fixed to a Gantry, a hook catches a Lifting Eye that comes within a block of it, while it gets a redstone signal")
            .pointAt(util.vector().centerOf(hookPos))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Over the load.
        scene.world().setKineticSpeed(shaft, 32);
        scene.world().moveSection(gantry, util.vector().of(4, 0, 0), 40);
        scene.idle(40);
        scene.world().setKineticSpeed(shaft, 0);
        scene.idle(10);

        // Signal on: a Redstone Block put next to the hook rides along with the gantry.
        ElementLink<WorldSectionElement> power =
            scene.world().showIndependentSection(util.select().position(redstone), Direction.SOUTH);
        scene.idle(10);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, true), false);
        // The joint pulls the ring's top into the slot: half a block up, into the hook's block.
        scene.world().moveSection(load, util.vector().of(0, 0.5, 0), 6);
        scene.overlay().showText(80)
            .text("Here a Redstone Block next to the hook, moving along with the Gantry, gives it the signal: the bolt shoots through the ring")
            .pointAt(util.vector().centerOf(eyePos).add(0, 0.4, 0))
            .placeNearTarget();
        scene.idle(90);

        // Carried away; the load leaves the stand and hangs from the hook.
        scene.world().setKineticSpeed(shaft, -32);
        scene.world().moveSection(gantry, util.vector().of(-3, 0, 0), 40);
        scene.world().moveSection(load, util.vector().of(-3, 0, 0), 40);
        scene.world().moveSection(power, util.vector().of(-3, 0, 0), 40);
        scene.idle(45);
        scene.world().setKineticSpeed(shaft, 0);

        // Signal off (the Redstone Block taken away): dropped.
        scene.world().hideIndependentSection(power, Direction.NORTH);
        scene.idle(10);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, false), false);
        scene.world().moveSection(load, util.vector().of(0, -1.5, 0), 10);
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Take the signal away and the hook lets go: the load drops, wherever it is. The next scene shows how to switch it from afar")
            .pointAt(util.vector().centerOf(3, 2, 4))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /**
     * Setting a hook's channel (owner, 28 November 2026). Structure auto_hook/channel
     * (generate_schematics.py, hook_channel): a Release Hook facing east at x 4, y 2, z 4, hanging
     * from an andesite casing at y 3, so its channel recess faces north, toward the camera; a Redstone Link and a lever
     * on the ground at x 2 and 3, y 1, z 6.
     */
    public static void channel(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("auto_hook_channel", "A Hook's Redstone Link Channel");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(5);

        BlockPos hookPos = util.grid().at(4, 2, 4);
        BlockPos link = util.grid().at(2, 1, 6);
        BlockPos lever = util.grid().at(3, 1, 6);
        scene.world().showSection(util.select().position(4, 3, 4), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(hookPos), Direction.DOWN);
        scene.idle(15);

        // The pads: red (first item) nearer the hook's front (east), blue behind it.
        Vec3 red = util.vector().of(hookPos.getX() + 11.5 / 16.0, hookPos.getY() + 12.5 / 16.0, hookPos.getZ() + 2.0 / 16.0);
        Vec3 blue = util.vector().of(hookPos.getX() + 4.5 / 16.0, hookPos.getY() + 12.5 / 16.0, hookPos.getZ() + 2.0 / 16.0);
        scene.overlay().showText(90)
            .text("Like a Redstone Link, every hook has a channel of its own: the red and the blue pad in the recess on its side")
            .pointAt(red)
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        scene.overlay().showControls(red, Pointing.DOWN, 30).rightClick().withItem(gold);
        scene.idle(7);
        setChannel(scene, util, hookPos, gold, iron);
        scene.overlay().showText(80)
            .text("Right-click each pad with an item to set the channel")
            .pointAt(blue)
            .placeNearTarget();
        scene.idle(25);
        scene.overlay().showControls(blue, Pointing.DOWN, 30).rightClick().withItem(iron);
        scene.idle(70);

        scene.world().showSection(util.select().position(link).add(util.select().position(lever)), Direction.DOWN);
        setChannel(scene, util, link, gold, iron);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("A Redstone Link with the same items on the same colours sends to it, for example from the crane's cab")
            .pointAt(util.vector().topOf(link))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(60);
        signal(scene, util, lever, link, true);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, true), false);
        scene.idle(50);
        scene.overlay().showText(100)
            .text("Redstone right next to the hook works too; on a moving contraption only redstone moving along with it, such as a Redstone Block")
            .pointAt(util.vector().centerOf(hookPos))
            .placeNearTarget();
        scene.idle(110);
        signal(scene, util, lever, link, false);
        scene.world().modifyBlocks(util.select().position(hookPos), s -> s.setValue(AutoHookBlock.LATCHED, false), false);
        scene.idle(10);
        scene.markAsFinished();
    }

    /** Sets a channel (the two frequency items) on a block with Create's link part: a Redstone Link or a hook. */
    private static void setChannel(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, ItemStack first, ItemStack last) {
        scene.world().modifyBlockEntityNBT(util.select().position(pos), SmartBlockEntity.class, nbt -> {
            nbt.put("FrequencyFirst", first.saveOptional(scene.world().getHolderLookupProvider()));
            nbt.put("FrequencyLast", last.saveOptional(scene.world().getHolderLookupProvider()));
        });
    }

    /** Turns the lever and the ground Redstone Link on or off (the hook listens on their channel). */
    private static void signal(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos lever, BlockPos groundLink,
                               boolean on) {
        Selection links = util.select().position(groundLink);
        scene.world().modifyBlocks(util.select().position(lever), s -> s.setValue(LeverBlock.POWERED, on), false);
        scene.world().modifyBlocks(links, s -> s.hasProperty(BlockStateProperties.POWERED)
            ? s.setValue(BlockStateProperties.POWERED, on) : s, false);
        scene.effects().indicateRedstone(lever);
    }
}

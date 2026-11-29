package dev.rawrland.constructionsite.client.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The Operator Console's Ponder scene (owner, 28 November 2026: it had none). Structure
 * operator_console/controls, written by tools/ponder/generate_schematics.py: the console at
 * x 4, y 1, z 4 facing south; a Redstone Link (receiver) at x 6, y 1, z 2 with a Redstone Lamp
 * beside it at x 7, y 1, z 2.
 */
final class ConsoleScenes {

    private ConsoleScenes() {
    }

    static void controls(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("operator_console_controls", "Using the Operator Console");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(5);

        BlockPos console = util.grid().at(4, 1, 4);
        BlockPos link = util.grid().at(6, 1, 2);
        BlockPos lamp = util.grid().at(7, 1, 2);
        Vec3 deck = util.vector().topOf(console);

        scene.world().showSection(util.select().position(console), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("The Operator Console is a control desk for vehicles: a cross of four buttons, four bonus buttons and five levers")
            .pointAt(deck)
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(util.select().position(link).add(util.select().position(lamp)), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80)
            .text("Every control sends on a Redstone Link frequency of its own")
            .pointAt(util.vector().topOf(link))
            .placeNearTarget();
        scene.idle(90);

        scene.overlay().showControls(deck, Pointing.DOWN, 40).rightClick().whileSneaking();
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Sneak and right-click it with an empty hand to set each control's two frequency items")
            .pointAt(deck)
            .placeNearTarget()
            .attachKeyFrame();
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        scene.world().modifyBlockEntityNBT(util.select().position(link),
            com.simibubi.create.foundation.blockEntity.SmartBlockEntity.class, nbt -> {
                nbt.put("FrequencyFirst", iron.saveOptional(scene.world().getHolderLookupProvider()));
                nbt.put("FrequencyLast", gold.saveOptional(scene.world().getHolderLookupProvider()));
            });
        scene.idle(100);

        scene.overlay().showControls(deck, Pointing.DOWN, 40).rightClick();
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Right-click it to take control: your keys work the console. Sneak to leave")
            .pointAt(deck)
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(100)
            .text("By default W, A, S and D work the cross, and Space, Q, E and C the bonus buttons")
            .pointAt(deck)
            .placeNearTarget();
        scene.idle(110);
        scene.overlay().showText(110)
            .text("R/F, T/G, Y/H, U/J and I/K push the five levers up and down. Every key can be changed in Controls, under Create: Construction Site")
            .pointAt(deck)
            .placeNearTarget();
        scene.idle(120);

        // A button held: its link sends 15.
        signal(scene, util, link, lamp, true);
        scene.overlay().showText(70)
            .text("Buttons send 15 while you hold them")
            .pointAt(util.vector().topOf(lamp))
            .placeNearTarget();
        scene.idle(80);
        signal(scene, util, link, lamp, false);
        scene.idle(10);

        scene.overlay().showText(100)
            .text("Levers send 0 to 15 and stay where you leave them. Scrolling on a lever moves it one step")
            .pointAt(deck)
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100)
            .text("A lever on the same frequency as a driven Hydraulic Cylinder sets its length: the lever's position becomes the cylinder's")
            .pointAt(deck)
            .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    /** Turns the receiving link and the lamp on or off. */
    private static void signal(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos link, BlockPos lamp, boolean on) {
        scene.world().modifyBlocks(util.select().position(link), s -> s.hasProperty(BlockStateProperties.POWERED)
            ? s.setValue(BlockStateProperties.POWERED, on) : s, false);
        scene.world().modifyBlocks(util.select().position(lamp), s -> s.setValue(RedstoneLampBlock.LIT, on), false);
        if (on) {
            scene.effects().indicateRedstone(link);
        }
    }
}

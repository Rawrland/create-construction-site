package dev.rawrland.constructionsite.client.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.rawrland.constructionsite.client.TelescopicBoomRenderer;
import dev.rawrland.constructionsite.content.boom.TelescopicBoomBlock;
import dev.rawrland.constructionsite.content.boom.TelescopicBoomBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;

/**
 * Ponder scenes of the Telescopic Boom (add-telescopic-boom). Structure files:
 * assets/create_construction_site/ponder/telescopic_boom/ (written by tools/ponder/generate_schematics.py).
 *
 * Scripted like the other scenes. A boom in a scene does not tick (its structure file marks it
 * "Ponder"): the script slides it out and in with glide, which the boom's renderer draws against
 * Ponder's clock, and moves what it carries as a section over the same ticks. The booms face west.
 */
final class BoomScenes {

    /** Rotation speed shown on the drive. */
    private static final int SPEED = 32;

    private BoomScenes() {
    }

    /** Slides the boom whose front block is anchor to the given offset over the given ticks. */
    private static void glide(SceneBuilder scene, BlockPos anchor, float to, int ticks) {
        scene.world().modifyBlockEntity(anchor, TelescopicBoomBlockEntity.class, boom -> {
            Level level = boom.getLevel();
            if (level != null) {
                boom.ponderGlide(to, ticks, TelescopicBoomRenderer.clock(level));
            }
        });
    }

    /** Sets whether the rearmost block passes the rotation through (redstone on it). */
    private static void through(SceneBuilder scene, SceneBuildingUtil util, BlockPos rear, boolean on) {
        scene.world().modifyBlocks(util.select().position(rear), state -> state.setValue(TelescopicBoomBlock.THROUGH, on), false);
    }

    // -------------------------------------------------------------- scenes

    /**
     * A Double boom 2 long, driven from behind, carries three glued casings out: it stops half way
     * when the rotation stops and goes on to the next whole block, then reversed rotation pulls it
     * back in with the casings, like a Sticky Mechanical Piston.
     */
    static void extending(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("telescopic_boom_extending", "Extending and Retracting");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);

        BlockPos front = util.grid().at(5, 1, 4);
        BlockPos rear = util.grid().at(6, 1, 4);
        Selection boom = util.select().fromTo(5, 1, 4, 6, 1, 4);
        Selection drive = util.select().fromTo(7, 1, 4, 8, 1, 4);
        Selection load = util.select().fromTo(4, 1, 4, 4, 2, 5);

        scene.world().showSection(boom, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
            .text("A Telescopic Boom slides out of itself, like a Mechanical Piston")
            .pointAt(util.vector().topOf(front))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(drive, Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80)
            .text("It is driven by rotation going in at the back of its rearmost block")
            .pointAt(util.vector().blockSurface(rear, Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        ElementLink<WorldSectionElement> carried = scene.world().showIndependentSection(load, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(4, 2, 4), Pointing.DOWN, 30)
            .rightClick()
            .withItem(AllItems.SUPER_GLUE.asStack());
        scene.idle(10);
        scene.overlay().showText(80)
            .text("The block in front of its tip, and everything attached to it, moves out with it")
            .pointAt(util.vector().topOf(4, 2, 4))
            .placeNearTarget();
        scene.idle(90);

        // Out one and a half blocks, then the rotation stops: on to the next whole block.
        scene.world().setKineticSpeed(drive, SPEED);
        scene.world().setKineticSpeed(boom, SPEED);
        glide(scene, front, 1.5F, 30);
        scene.world().moveSection(carried, util.vector().of(-1.5, 0, 0), 30);
        scene.overlay().showText(60)
            .text("Turned one way, it extends")
            .pointAt(util.vector().topOf(3, 1, 4))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(30);
        scene.world().setKineticSpeed(drive, 0);
        scene.world().setKineticSpeed(boom, 0);
        glide(scene, front, 2.0F, 20);
        scene.world().moveSection(carried, util.vector().of(-0.5, 0, 0), 20);
        // The first text shows 60 ticks: wait them out before the next (owner, 5 December 2026: two
        // texts overlapped for a moment).
        scene.idle(35);
        scene.overlay().showText(80)
            .text("When the rotation stops, it goes on to the next whole block and stops there")
            .pointAt(util.vector().topOf(3, 1, 4))
            .placeNearTarget();
        scene.idle(90);
        scene.overlay().showText(80)
            .text("A Double Telescopic Boom reaches twice its length")
            .pointAt(util.vector().topOf(4, 1, 4))
            .placeNearTarget();
        scene.idle(90);

        // Back in, bringing the casings like a sticky piston.
        scene.world().setKineticSpeed(drive, -SPEED);
        scene.world().setKineticSpeed(boom, -SPEED);
        glide(scene, front, 0.0F, 40);
        scene.world().moveSection(carried, util.vector().of(2, 0, 0), 40);
        scene.overlay().showText(90)
            .text("Turned the other way, it pulls back in and brings the blocks in front of its tip, like a Sticky Mechanical Piston")
            .pointAt(util.vector().topOf(front))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(40);
        scene.world().setKineticSpeed(drive, 0);
        scene.world().setKineticSpeed(boom, 0);
        scene.idle(60);
        scene.markAsFinished();
    }

    /**
     * An extended Double boom with a fan at its tip: redstone on the rearmost block holds the boom
     * and the rotation turns the fan; without it, the same rotation pulls the boom in with the fan.
     */
    static void clutch(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("telescopic_boom_clutch", "Passing Rotation Through");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);

        BlockPos front = util.grid().at(5, 1, 4);
        BlockPos rear = util.grid().at(6, 1, 4);
        BlockPos lever = util.grid().at(6, 2, 4);
        BlockPos fan = util.grid().at(2, 1, 4);
        Selection boom = util.select().fromTo(5, 1, 4, 6, 1, 4);
        Selection drive = util.select().fromTo(7, 1, 4, 8, 1, 4);

        scene.world().showSection(boom, Direction.DOWN);
        scene.world().showSection(drive, Direction.DOWN);
        scene.idle(10);
        ElementLink<WorldSectionElement> fanLink =
            scene.world().showIndependentSection(util.select().position(fan), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
            .text("One shaft runs through the whole boom, out to its tip")
            .pointAt(util.vector().blockSurface(util.grid().at(3, 1, 4), Direction.WEST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(15);
        scene.world().modifyBlocks(util.select().position(lever), state -> state.setValue(LeverBlock.POWERED, true), false);
        through(scene, util, rear, true);
        scene.world().setKineticSpeed(drive, -SPEED);
        scene.world().setKineticSpeed(boom, -SPEED);
        scene.world().setKineticSpeed(util.select().position(fan), -SPEED);
        scene.overlay().showText(90)
            .text("With redstone on its rearmost block, the boom holds still and the rotation passes through to its tip, like an engaged Clutch")
            .pointAt(util.vector().topOf(fan))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Redstone off: the same rotation moves the boom again, here back in, bringing the fan.
        scene.world().modifyBlocks(util.select().position(lever), state -> state.setValue(LeverBlock.POWERED, false), false);
        through(scene, util, rear, false);
        scene.world().setKineticSpeed(util.select().position(fan), 0);
        glide(scene, front, 0.0F, 40);
        scene.world().moveSection(fanLink, util.vector().of(2, 0, 0), 40);
        scene.overlay().showText(80)
            .text("Without redstone, the same rotation moves the boom again")
            .pointAt(util.vector().topOf(lever))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(40);
        scene.world().setKineticSpeed(drive, 0);
        scene.world().setKineticSpeed(boom, 0);
        scene.idle(60);
        scene.markAsFinished();
    }

    /**
     * A row of three Double blocks extends to twice its length; a Triple boom extends to three
     * times, middle section first; a 2 x 2 boom has its shaft in one corner, which the Wrench moves.
     */
    static void sizes(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("telescopic_boom_sizes", "Lengths and Sizes");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(10);

        BlockPos doubleFront = util.grid().at(6, 1, 1);
        BlockPos tripleFront = util.grid().at(7, 1, 3);
        BlockPos squareFront = util.grid().at(7, 1, 6);

        scene.world().showSection(util.select().fromTo(6, 1, 1, 8, 1, 1), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
            .text("Boom blocks placed in a row, facing the same way, join into one longer boom, up to 12 blocks long for both versions")
            .pointAt(util.vector().topOf(7, 1, 1))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);
        glide(scene, doubleFront, 3.0F, 60);
        scene.overlay().showText(80)
            .text("This Double Telescopic Boom is 3 blocks long and reaches 6. At 12 blocks, a Double reaches 24 and a Triple 36")
            .pointAt(util.vector().topOf(4, 1, 1))
            .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().fromTo(7, 1, 3, 8, 1, 3), Direction.DOWN);
        scene.idle(15);
        glide(scene, tripleFront, 4.0F, 80);
        scene.overlay().showText(90)
            .text("A Triple Telescopic Boom reaches three times its length. Its middle section goes out first, then the inner one")
            .pointAt(util.vector().topOf(5, 1, 3))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(util.select().fromTo(7, 1, 5, 8, 2, 6), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("Four rows side by side in a square join into one 2 x 2 boom, up to 20 blocks long: a Double then reaches 40, a Triple 60")
            .pointAt(util.vector().topOf(7, 2, 6))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(80)
            .text("Its shaft runs through one corner only")
            .pointAt(util.vector().blockSurface(util.grid().at(8, 1, 6), Direction.EAST))
            .placeNearTarget();
        scene.idle(90);

        // The Wrench on the back block of the top right column (seen from behind) moves the shaft there.
        BlockPos newBack = util.grid().at(8, 2, 5);
        scene.overlay().showControls(util.vector().blockSurface(newBack, Direction.EAST), Pointing.DOWN, 30)
            .rightClick()
            .withItem(AllItems.WRENCH.asStack());
        scene.idle(10);
        scene.world().modifyBlockEntityNBT(util.select().position(squareFront), TelescopicBoomBlockEntity.class,
            tag -> tag.putInt("ShaftCorner", 3));
        scene.world().modifyBlocks(util.select().fromTo(7, 1, 6, 8, 1, 6),
            state -> state.setValue(TelescopicBoomBlock.SHAFT, false), false);
        scene.world().modifyBlocks(util.select().fromTo(7, 2, 5, 8, 2, 5),
            state -> state.setValue(TelescopicBoomBlock.SHAFT, true), false);
        scene.overlay().showText(90)
            .text("A Wrench on a back block moves the shaft to that block's column")
            .pointAt(util.vector().blockSurface(newBack, Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
            .text("A boom block placed on its back adds a whole slice of four. Sneak to place a single block")
            .pointAt(util.vector().topOf(8, 2, 6))
            .placeNearTarget();
        scene.idle(100);

        glide(scene, squareFront, 4.0F, 80);
        scene.idle(90);
        scene.markAsFinished();
    }
}

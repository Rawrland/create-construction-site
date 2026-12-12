package dev.rawrland.constructionsite.client.ponder;

import com.simibubi.create.AllItems;
import dev.rawrland.constructionsite.content.bucket.ExcavatorBucketBlock;
import dev.rawrland.constructionsite.registry.ModBlocks;
import dev.rawrland.constructionsite.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ponder scenes of the Excavator Bucket. Structure files: assets/create_construction_site/ponder/excavator_bucket/.
 *
 * The buckets face west (open side toward -x). A bucket's anchor, its bottom front left block,
 * is the one with the lowest x and the highest z.
 *
 * Scenes are scripted: what a bucket digs and empties is set by the script (see {@link ToolSceneHelper}),
 * and the bucket's own renderer draws its load from that.
 */
final class BucketScenes {

    /** The three buckets of the sizes scene: front x, height, and how many blocks each grows on each side. */
    private static final int[][] BUCKETS = {
        {1, 1, 1},
        {3, 2, 2},
        {6, 3, 3},
    };
    /** The middle of every bucket's width in the sizes scene. */
    private static final int MIDDLE_Z = 4;

    private BucketScenes() {
    }

    /**
     * First a single bucket on its own. Then a 2 and a 3 high bucket behind it. Each starts one block wide and
     * grows a block on each side at a time until it is as wide as it can be (3, 5, 7).
     * Then a whole row on top of the 2 high one, which makes it 3 high and still 2 deep: height
     * and depth are free of each other, and a click on any side adds a row (owner, 12 December 2026).
     * Then the wrench on the biggest one: door bucket and back. (Picking up a slice is not shown, owner, 27 October 2026.)
     */
    static void sizes(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("excavator_bucket_sizes", "Sizes and the Wrench");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.9F);
        scene.showBasePlate();
        scene.idle(10);

        // First a single bucket, and what it is for.
        BlockPos single = util.grid().at(1, 1, MIDDLE_Z);
        scene.world().showSection(util.select().position(single), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80)
            .text("Excavator Buckets dig loose material and carry it when a moving contraption pushes them into it")
            .pointAt(util.vector().topOf(single))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // Then the two bigger heights, one block wide each.
        for (int i = 1; i < BUCKETS.length; i++) {
            int x = BUCKETS[i][0], height = BUCKETS[i][1];
            Selection slice = sliceAt(util, x, height, MIDDLE_Z);
            scene.world().showSection(slice, Direction.DOWN);
            scene.idle(8);
            ToolSceneHelper.joinBuckets(scene, slice, util.grid().at(x, 1, MIDDLE_Z), height, height, 1);
            scene.effects().indicateSuccess(util.grid().at(x, height, MIDDLE_Z));
            scene.idle(12);
        }
        scene.overlay().showText(80)
            .text("A bucket is 1 to 3 blocks high and 1 to 3 blocks deep, each on its own; the config allows up to 10")
            .pointAt(util.vector().topOf(6, 3, MIDDLE_Z))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // Each grows a block on each side at a time, until it is as wide as it can be.
        scene.overlay().showText(70)
            .text("Bucket blocks placed beside a bucket make it wider")
            .pointAt(util.vector().topOf(3, 2, MIDDLE_Z + 1))
            .placeNearTarget()
            .attachKeyFrame();
        for (int step = 1; step <= 3; step++) {
            for (int[] bucket : BUCKETS) {
                if (step > bucket[2]) {
                    continue;
                }
                int x = bucket[0], height = bucket[1];
                scene.world().showSection(sliceAt(util, x, height, MIDDLE_Z - step)
                    .add(sliceAt(util, x, height, MIDDLE_Z + step)), Direction.DOWN);
            }
            scene.idle(10);
            for (int[] bucket : BUCKETS) {
                if (step > bucket[2]) {
                    continue;
                }
                int x = bucket[0], height = bucket[1];
                ToolSceneHelper.joinBuckets(scene, bucketBlocks(util, x, height, step),
                    util.grid().at(x, 1, MIDDLE_Z + step), height, height, 2 * step + 1);
                scene.effects().indicateSuccess(util.grid().at(x, height, MIDDLE_Z + step));
            }
            scene.idle(20);
        }
        scene.idle(30);
        scene.overlay().showText(90)
            .text("The bigger of its height and depth sets how wide it can get: 3 blocks at 1, 5 at 2 and 7 at 3")
            .pointAt(util.vector().topOf(6, 3, 1))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // A whole row on top of the 2 high bucket: it becomes 3 high and stays 2 deep.
        BlockPos clicked = util.grid().at(3, 2, MIDDLE_Z);
        scene.overlay().showText(90)
            .text("Placing a bucket on any side of a bucket adds the whole row there: on top it gets higher, at the back deeper")
            .pointAt(util.vector().topOf(clicked))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(20);
        scene.overlay().showControls(util.vector().topOf(clicked), Pointing.DOWN, 30)
            .rightClick()
            .withItem(ModItems.EXCAVATOR_BUCKET.get().getDefaultInstance());
        scene.idle(10);
        Selection row = util.select().fromTo(3, 3, MIDDLE_Z - 2, 4, 3, MIDDLE_Z + 2);
        BlockState bucketBlock = ModBlocks.EXCAVATOR_BUCKET.get().defaultBlockState()
            .setValue(ExcavatorBucketBlock.FACING, Direction.WEST)
            .setValue(ExcavatorBucketBlock.JOINED, true);
        scene.world().setBlocks(row, bucketBlock, false);
        scene.world().showSection(row, Direction.DOWN);
        scene.idle(10);
        ToolSceneHelper.joinBuckets(scene, util.select().fromTo(3, 1, MIDDLE_Z - 2, 4, 3, MIDDLE_Z + 2),
            util.grid().at(3, 1, MIDDLE_Z + 2), 3, 2, 5);
        scene.effects().indicateSuccess(util.grid().at(3, 3, MIDDLE_Z));
        scene.idle(90);

        // The wrench makes the biggest bucket a door bucket and back. The door is at the back, so turn the view round.
        Selection biggest = bucketBlocks(util, 6, 3, 3);
        BlockPos backMiddle = util.grid().at(8, 2, MIDDLE_Z);
        scene.rotateCameraY(180);
        scene.idle(25);
        scene.overlay().showText(80)
            .text("Use a Wrench to switch between a normal bucket and a square door bucket")
            .pointAt(util.vector().blockSurface(backMiddle, Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(20);
        for (boolean door : new boolean[] {true, false}) {
            scene.overlay().showControls(util.vector().blockSurface(backMiddle, Direction.EAST), Pointing.DOWN, 20)
                .rightClick()
                .withItem(AllItems.WRENCH.asStack());
            scene.idle(7);
            ToolSceneHelper.setDoorBucket(scene, biggest, door);
            scene.idle(30);
        }
        scene.rotateCameraY(-180);
        scene.idle(25);

        scene.markAsFinished();
    }

    // ----------------------------------------------------------------- emptying

    /**
     * A full bucket 1 high and 3 wide is tipped forward about its front bottom edge. At about 20
     * degrees the first block comes out, the newest first; the last leaves at about 45 degrees.
     * The blocks fall and form a heap.
     */
    static void emptying(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("excavator_bucket_emptying", "Emptying");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(5);

        Selection bucket = util.select().fromTo(4, 3, 3, 4, 3, 5);
        ElementLink<WorldSectionElement> bucketLink = scene.world().showIndependentSection(bucket, Direction.DOWN);
        // Tipped about the front bottom edge, the lip, along the bucket's width.
        scene.world().configureCenterOfRotation(bucketLink, util.vector().of(4, 3, 4.5));
        scene.idle(20);

        scene.overlay().showText(80)
            .text("On a moving contraption, an Excavator Bucket empties when it is tipped so its open side points down")
            .pointAt(util.vector().topOf(4, 3, 4))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // Tip to about 20 degrees: a full bucket starts to spill.
        scene.world().rotateSection(bucketLink, 0, 0, 20, 20);
        scene.idle(25);
        // The newest block first, then the others, while it tips further to 45 degrees.
        int[] order = {5, 4, 3};
        BlockPos[] landing = {util.grid().at(3, 1, 4), util.grid().at(3, 1, 3), util.grid().at(3, 1, 5)};
        for (int i = 0; i < order.length; i++) {
            ToolSceneHelper.emptyBuckets(scene, util.select().position(4, 3, order[i]));
            scene.world().setBlock(landing[i], Blocks.DIRT.defaultBlockState(), true);
            scene.world().showSection(util.select().position(landing[i]), Direction.DOWN);
            scene.world().rotateSection(bucketLink, 0, 0, 25.0 / order.length, 10);
            scene.idle(12);
        }
        scene.idle(10);
        scene.overlay().showText(90)
            .text("The load comes out as a stream, newest blocks first, falls, and lands as a heap")
            .pointAt(util.vector().topOf(3, 1, 4))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90)
            .text("A full bucket starts to spill at about 20 degrees; the last block leaves at about 45")
            .pointAt(util.vector().topOf(4, 3, 4))
            .placeNearTarget();
        scene.idle(100);

        // Back to level.
        scene.world().rotateSection(bucketLink, 0, 0, -45, 30);
        scene.idle(40);
        scene.markAsFinished();
    }

    // -------------------------------------------------------------- door bucket

    /**
     * A full door bucket 1 high and 3 wide, held above the ground, tipping back about its back
     * bottom edge. Its door stays latched until a block of redstone is put against its side; then it swings
     * open, hanging plumb, and the load comes out behind the back, newest first, and lands as a
     * heap; levelled again, the door shuts.
     * Uses the emptying scene's structure, made a door bucket by the script.
     */
    static void door(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("excavator_bucket_door", "Door Bucket");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(5);

        Selection bucket = util.select().fromTo(4, 3, 3, 4, 3, 5);
        ToolSceneHelper.setDoorBucket(scene, bucket, true);
        ElementLink<WorldSectionElement> bucketLink = scene.world().showIndependentSection(bucket, Direction.DOWN);
        // Tipped back about the back bottom edge, along the bucket's width.
        scene.world().configureCenterOfRotation(bucketLink, util.vector().of(5, 3, 4.5));
        // The door is on the back, so look at the bucket from behind.
        scene.rotateCameraY(180);
        scene.idle(30);

        scene.overlay().showText(80)
            .text("A Wrench turns an Excavator Bucket into a door bucket: a square box whose back is a door")
            .pointAt(util.vector().blockSurface(util.grid().at(4, 3, 4), Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // Tipped back without a signal, the latch holds the door shut.
        scene.world().rotateSection(bucketLink, 0, 0, -20, 20);
        scene.idle(25);
        scene.overlay().showText(80)
            .text("Tipped back, its door stays latched until one of its blocks gets a redstone signal")
            .pointAt(util.vector().blockSurface(util.grid().at(4, 3, 4), Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // A block of redstone against the side of the bucket releases the latch: the door swings open and
        // the load starts to come out. Ponder only sets blocks inside the scene's bounds, which end at the
        // bucket's height, so it goes beside the bucket, not on top. Shown as a section of its own,
        // turned with the bucket.
        BlockPos signal = util.grid().at(4, 3, 2);
        scene.world().setBlock(signal, Blocks.REDSTONE_BLOCK.defaultBlockState(), false);
        ElementLink<WorldSectionElement> signalLink = scene.world().showIndependentSection(
            util.select().position(signal), Direction.DOWN);
        scene.world().configureCenterOfRotation(signalLink, util.vector().of(5, 3, 4.5));
        scene.world().rotateSection(signalLink, 0, 0, -20, 0);
        scene.idle(15);
        ToolSceneHelper.setDoorOpen(scene, bucket, 20.0F);
        scene.idle(10);
        int[] order = {5, 4, 3};
        BlockPos[] landing = {util.grid().at(5, 1, 4), util.grid().at(5, 1, 3), util.grid().at(5, 1, 5)};
        float angle = 20.0F;
        for (int i = 0; i < order.length; i++) {
            ToolSceneHelper.emptyBuckets(scene, util.select().position(4, 3, order[i]));
            scene.world().setBlock(landing[i], Blocks.DIRT.defaultBlockState(), true);
            scene.world().showSection(util.select().position(landing[i]), Direction.DOWN);
            scene.world().rotateSection(bucketLink, 0, 0, -25.0 / order.length, 10);
            scene.world().rotateSection(signalLink, 0, 0, -25.0 / order.length, 10);
            angle += 25.0F / order.length;
            ToolSceneHelper.setDoorOpen(scene, bucket, angle);
            scene.idle(12);
        }
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Unlatched, the door swings open like a Dump Body's tailgate, and the load streams out behind it")
            .pointAt(util.vector().topOf(5, 1, 4))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        // Redstone taken away, back to level: the door shuts.
        scene.world().hideIndependentSection(signalLink, Direction.UP);
        scene.idle(15);
        scene.world().rotateSection(bucketLink, 0, 0, 45, 30);
        scene.idle(25);
        ToolSceneHelper.setDoorOpen(scene, bucket, 0.0F);
        scene.idle(15);
        scene.overlay().showText(90)
            .text("On a vehicle, place a Redstone Link next to it to open it from the cab")
            .pointAt(util.vector().topOf(4, 3, 4))
            .placeNearTarget();
        scene.idle(100);
        scene.overlay().showText(90)
            .text("Level, the door shuts and the bucket keeps its load. Tipped forward, it empties over its lip like any bucket")
            .pointAt(util.vector().blockSurface(util.grid().at(4, 3, 4), Direction.EAST))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(100);

        scene.rotateCameraY(-180);
        scene.idle(25);
        scene.markAsFinished();
    }

    /** One slice of a bucket: every block at one place along its width. */
    private static Selection sliceAt(SceneBuildingUtil util, int frontX, int height, int z) {
        return util.select().fromTo(frontX, 1, z, frontX + height - 1, height, z);
    }

    /** All blocks of a bucket that has grown the given number of blocks to each side of the middle. */
    private static Selection bucketBlocks(SceneBuildingUtil util, int frontX, int height, int grown) {
        return util.select().fromTo(frontX, 1, MIDDLE_Z - grown, frontX + height - 1, height, MIDDLE_Z + grown);
    }
}

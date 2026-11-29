package dev.rawrland.constructionsite.client.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.rawrland.constructionsite.content.cylinder.CylinderMountBlockEntity;
import dev.rawrland.constructionsite.registry.ModItems;
import java.util.UUID;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.Vec3;

/**
 * The Hydraulic Cylinder's and the Cylinder Mount's Ponder scene (owner, 28 November 2026: the
 * cylinder and its mounts had none). Structure hydraulic_cylinder/linking, written by
 * tools/ponder/generate_schematics.py: two Cylinder Mounts on the ground at x 2 and 6, y 1, z 4
 * (the barrel's at x 2), their pins turned across the cylinder (owner, 28 November 2026), and a lever beside the barrel's mount at x 2, y 1, z 5, shown later.
 *
 * Linking is scripted: both mounts get the same link in their saved data, as the item gives them.
 * A driven cylinder only moves physics bodies (Create Aeronautics), so its length is told, not shown.
 */
final class CylinderScenes {

    /** The scene's own link id, so it never meets a cylinder in the player's world. */
    private static final UUID LINK = new UUID(0x50D7_C7A1L, 0x0000_0001L);
    /** The pins are 4 blocks apart: a 2-block tube is fully out there. */
    private static final float TUBE = 2.0F;

    private CylinderScenes() {
    }

    static void linking(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("hydraulic_cylinder_linking", "Linking and Setting a Hydraulic Cylinder");
        scene.configureBasePlate(0, 0, 9);
        scene.showBasePlate();
        scene.idle(5);

        BlockPos barrel = util.grid().at(2, 1, 4);
        BlockPos rod = util.grid().at(6, 1, 4);
        BlockPos lever = util.grid().at(2, 1, 5);
        ItemStack cylinder = new ItemStack(ModItems.HYDRAULIC_CYLINDER.get());

        scene.world().showSection(util.select().position(barrel), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(rod), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80)
            .text("Cylinder Mounts hold the two ends of a Hydraulic Cylinder")
            .pointAt(util.vector().topOf(barrel))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        // Linking: first mount, then the second.
        scene.overlay().showControls(util.vector().topOf(barrel), Pointing.DOWN, 30).rightClick().withItem(cylinder);
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Right-click one mount with a Hydraulic Cylinder, then the other: the barrel sits at the first, the rod at the second")
            .pointAt(util.vector().topOf(barrel))
            .placeNearTarget();
        scene.idle(40);
        scene.overlay().showControls(util.vector().topOf(rod), Pointing.DOWN, 30).rightClick().withItem(cylinder);
        scene.idle(10);
        link(scene, util, barrel, true);
        link(scene, util, rod, false);
        scene.idle(50);

        Vec3 middle = util.vector().centerOf(4, 1, 4).add(0, 0.2, 0);
        scene.overlay().showControls(util.vector().topOf(rod), Pointing.DOWN, 30).rightClick()
            .withItem(AllItems.WRENCH.asStack());
        scene.idle(10);
        scene.overlay().showText(80)
            .text("The wrench turns a mount's pin by 90 degrees, so it lies across the swing")
            .pointAt(util.vector().topOf(rod))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(90);

        scene.overlay().showControls(util.vector().topOf(barrel), Pointing.DOWN, 30).rightClick();
        scene.idle(10);
        scene.overlay().showText(100)
            .text("An empty hand on a mount opens its settings: decorative or driven, tube length, speed and redstone direction")
            .pointAt(util.vector().topOf(barrel))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(110);

        // Driven: redstone at the barrel's mount.
        scene.world().showSection(util.select().position(lever), Direction.DOWN);
        scene.idle(10);
        scene.world().modifyBlocks(util.select().position(lever), s -> s.setValue(LeverBlock.POWERED, true), false);
        scene.effects().indicateRedstone(lever);
        scene.overlay().showText(100)
            .text("Set to driven, the cylinder follows the redstone at its barrel's mount: no signal pulls it all the way in, a full signal pushes it all the way out, and a weaker one stops it part way")
            .pointAt(util.vector().centerOf(lever))
            .placeNearTarget()
            .attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100)
            .text("It moves whatever its mounts are built on: on a Create Aeronautics vehicle it can raise a boom or tip a bucket arm")
            .pointAt(middle)
            .placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }

    /** Gives a mount the scene's cylinder, as the item does when it links two mounts. */
    private static void link(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, boolean barrelEnd) {
        scene.world().modifyBlockEntityNBT(util.select().position(pos), CylinderMountBlockEntity.class, nbt -> {
            nbt.putUUID("CylinderLink", LINK);
            nbt.putBoolean("BarrelEnd", barrelEnd);
            nbt.putFloat("TubeLength", TUBE);
            nbt.putBoolean("Driven", false);
            nbt.putFloat("Speed", CylinderMountBlockEntity.DEFAULT_SPEED);
            nbt.putBoolean("Inverted", false);
            nbt.putInt("Signal", 0);
        });
    }
}

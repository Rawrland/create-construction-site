package dev.rawrland.constructionsite.client.ponder;

import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.compat.Mods;
import dev.rawrland.constructionsite.compat.aeronautics.client.BucketRopeScene;
import dev.rawrland.constructionsite.compat.aeronautics.client.SimulatedContraptionScenes;
import dev.rawrland.constructionsite.registry.ModItems;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Tells Create's Ponder which scenes this mod has. Holding W over an item opens its scenes.
 * Added on the client in {@link dev.rawrland.constructionsite.CreateConstructionSiteClient}.
 * See docs/notes/create-ponder.md.
 */
public class ConstructionSitePonderPlugin implements PonderPlugin {

    /**
     * The Ponder index groups (owner, 28 November 2026). Each shows the plain brass version of a
     * tool only, not every paint colour (all colours still open the same scenes).
     * <ul>
     *     <li>Construction Tools: everything the mod builds machines from.</li>
     *     <li>Earthmoving: the tools that dig, push, carry and tip loose ground (dirt, sand, gravel...).</li>
     *     <li>Cranes &amp; Hydraulics: booms, cylinders, the console and the hooks, which lift and reach.</li>
     * </ul>
     */
    public static final ResourceLocation CONSTRUCTION_TOOLS = id("construction_tools");
    public static final ResourceLocation EARTHMOVING = id("earthmoving");
    public static final ResourceLocation CRANES_AND_HYDRAULICS = id("cranes_and_hydraulics");

    @Override
    public String getModId() {
        return CreateConstructionSite.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        // Every paint version opens the same scenes; the scenes show the bare tools.
        PonderSceneRegistrationHelper<DeferredItem<?>> items = helper.withKeyFunction(DeferredItem::getId);

        items.forComponents(ModItems.EXCAVATOR_BUCKETS.all())
            .addStoryBoard(id("excavator_bucket/sizes"), BucketScenes::sizes, CONSTRUCTION_TOOLS, EARTHMOVING)
            .addStoryBoard(id("excavator_bucket/digging"), ContraptionScenes::digging)
            .addStoryBoard(id("excavator_bucket/emptying"), BucketScenes::emptying)
            .addStoryBoard(id("excavator_bucket/emptying"), BucketScenes::door);

        items.forComponents(ModItems.BULLDOZER_BLADES.all())
            .addStoryBoard(id("bulldozer_blade/sizes"), BladeScenes::sizes, CONSTRUCTION_TOOLS, EARTHMOVING)
            .addStoryBoard(id("bulldozer_blade/gaps"), ContraptionScenes::gaps)
            .addStoryBoard(id("bulldozer_blade/full"), BladeScenes::full);

        items.forComponents(ModItems.DUMP_BODIES.all())
            .addStoryBoard(id("dump_body/sizes"), DumpBodyScenes::sizes, CONSTRUCTION_TOOLS, EARTHMOVING)
            .addStoryBoard(id("dump_body/loading"), DumpBodyScenes::loading)
            .addStoryBoard(id("dump_body/tipping"), DumpBodyScenes::tipping);

        // Both boom versions, in every colour, open the same scenes (add-telescopic-boom); the scenes show the bare boom.
        java.util.List<DeferredItem<?>> booms = new java.util.ArrayList<>(ModItems.DOUBLE_TELESCOPIC_BOOMS.all());
        booms.addAll(ModItems.TRIPLE_TELESCOPIC_BOOMS.all());
        items.forComponents(booms)
            .addStoryBoard(id("telescopic_boom/extending"), BoomScenes::extending, CONSTRUCTION_TOOLS, CRANES_AND_HYDRAULICS)
            .addStoryBoard(id("telescopic_boom/clutch"), BoomScenes::clutch)
            .addStoryBoard(id("telescopic_boom/sizes"), BoomScenes::sizes);

        // Hydraulic Cylinder (every colour) and Cylinder Mount; Operator Console (owner, 28 November 2026).
        java.util.List<DeferredItem<?>> cylinderParts = new java.util.ArrayList<>(ModItems.HYDRAULIC_CYLINDERS.all());
        cylinderParts.add(ModItems.CYLINDER_MOUNT);
        items.forComponents(cylinderParts)
            .addStoryBoard(id("hydraulic_cylinder/linking"), CylinderScenes::linking, CONSTRUCTION_TOOLS, CRANES_AND_HYDRAULICS);
        items.forComponents(ModItems.OPERATOR_CONSOLES.all())
            .addStoryBoard(id("operator_console/controls"), ConsoleScenes::controls, CONSTRUCTION_TOOLS, CRANES_AND_HYDRAULICS);

        // The vehicle scenes need Create Aeronautics' Offroad part (the wheels), which stays optional.
        if (Mods.OFFROAD) {
            items.forComponents(ModItems.EXCAVATOR_BUCKETS.all())
                .addStoryBoard(id("excavator_bucket/simulated"), SimulatedContraptionScenes::bucket);
            items.forComponents(ModItems.BULLDOZER_BLADES.all())
                .addStoryBoard(id("bulldozer_blade/simulated"), SimulatedContraptionScenes::blade);
        }
        items.forComponents(ModItems.EXCAVATOR_BUCKETS.all())
            .addStoryBoard(id("excavator_bucket/rope"), BucketRopeScene::rope);
        items.forComponents(ModItems.DUMP_BODIES.all())
            .addStoryBoard(id("dump_body/simulated"), SimulatedContraptionScenes::dumpBody);
        // The hooks (add-auto-hook; owner, 28 November 2026): both hooks and the eye open the same
        // three scenes: the two hooks and one on a Gantry, the channel, hooks on a rope.
        java.util.List<DeferredItem<?>> hookItems = new java.util.ArrayList<>(ModItems.AUTO_HOOKS.all());
        hookItems.addAll(ModItems.CRANE_HOOKS.all());
        hookItems.add(ModItems.LIFTING_EYE);
        items.forComponents(hookItems)
            .addStoryBoard(id("auto_hook/hooks"), HookScenes::hooks,
                CONSTRUCTION_TOOLS, CRANES_AND_HYDRAULICS)
            .addStoryBoard(id("auto_hook/channel"), HookScenes::channel)
            .addStoryBoard(id("auto_hook/lifting"), HookScenes::lifting);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(CONSTRUCTION_TOOLS)
            .addToIndex()
            .item(ModItems.EXCAVATOR_BUCKET.get(), true, false)
            .title("Construction Tools")
            .description("Everything this mod adds for building construction machines")
            .register();
        helper.registerTag(EARTHMOVING)
            .addToIndex()
            .item(ModItems.BULLDOZER_BLADE.get(), true, false)
            .title("Earthmoving")
            .description("Tools that dig, push, carry and tip loose ground: dirt, sand, gravel and more")
            .register();
        helper.registerTag(CRANES_AND_HYDRAULICS)
            .addToIndex()
            .item(ModItems.CRANE_HOOK.get(), true, false)
            .title("Cranes & Hydraulics")
            .description("Booms, hydraulic cylinders and hooks that lift, reach and hold loads")
            .register();

        PonderTagRegistrationHelper<DeferredItem<?>> items = helper.withKeyFunction(DeferredItem::getId);
        java.util.List<DeferredItem<?>> earthmoving = java.util.List.of(
            ModItems.EXCAVATOR_BUCKET, ModItems.BULLDOZER_BLADE, ModItems.DUMP_BODY);
        java.util.List<DeferredItem<?>> lifting = java.util.List.of(
            ModItems.DOUBLE_TELESCOPIC_BOOM, ModItems.TRIPLE_TELESCOPIC_BOOM,
            ModItems.HYDRAULIC_CYLINDER, ModItems.CYLINDER_MOUNT, ModItems.OPERATOR_CONSOLE,
            ModItems.CRANE_HOOK, ModItems.AUTO_HOOK, ModItems.LIFTING_EYE);
        var all = items.addToTag(CONSTRUCTION_TOOLS);
        earthmoving.forEach(all::add);
        lifting.forEach(all::add);
        var earth = items.addToTag(EARTHMOVING);
        earthmoving.forEach(earth::add);
        var cranes = items.addToTag(CRANES_AND_HYDRAULICS);
        lifting.forEach(cranes::add);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateConstructionSite.MODID, path);
    }
}

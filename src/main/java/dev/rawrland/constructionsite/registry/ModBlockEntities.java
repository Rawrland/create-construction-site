package dev.rawrland.constructionsite.registry;


import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.blade.BulldozerBladeBlockEntity;
import dev.rawrland.constructionsite.content.bucket.ExcavatorBucketBlockEntity;
import dev.rawrland.constructionsite.content.dumpbody.DumpBodyBlockEntity;
import dev.rawrland.constructionsite.content.cylinder.CylinderMountBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateConstructionSite.MODID);

    // One type per tool serves all its paint versions.

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExcavatorBucketBlockEntity>> EXCAVATOR_BUCKET =
        BLOCK_ENTITY_TYPES.register("excavator_bucket", () -> BlockEntityType.Builder.of(
            ExcavatorBucketBlockEntity::new,
            ModBlocks.EXCAVATOR_BUCKETS.blocks()
        ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BulldozerBladeBlockEntity>> BULLDOZER_BLADE =
        BLOCK_ENTITY_TYPES.register("bulldozer_blade", () -> BlockEntityType.Builder.of(
            BulldozerBladeBlockEntity::new,
            ModBlocks.BULLDOZER_BLADES.blocks()
        ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DumpBodyBlockEntity>> DUMP_BODY =
        BLOCK_ENTITY_TYPES.register("dump_body", () -> BlockEntityType.Builder.of(
            DumpBodyBlockEntity::new,
            ModBlocks.DUMP_BODIES.blocks()
        ).build(null));

    /** One end of a hydraulic cylinder (add-hydraulic-cylinder, add-cylinder-push). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CylinderMountBlockEntity>> CYLINDER_MOUNT =
        BLOCK_ENTITY_TYPES.register("cylinder_mount", () -> BlockEntityType.Builder.of(
            CylinderMountBlockEntity::new,
            ModBlocks.CYLINDER_MOUNT.get()
        ).build(null));

    /** Operator Console (add-operator-console). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.rawrland.constructionsite.content.console.OperatorConsoleBlockEntity>> OPERATOR_CONSOLE =
        BLOCK_ENTITY_TYPES.register("operator_console", () -> BlockEntityType.Builder.of(
            dev.rawrland.constructionsite.content.console.OperatorConsoleBlockEntity::new,
            ModBlocks.OPERATOR_CONSOLES.blocks()
        ).build(null));

    /** Telescopic boom (add-telescopic-boom). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.rawrland.constructionsite.content.boom.TelescopicBoomBlockEntity>> TELESCOPIC_BOOM =
        BLOCK_ENTITY_TYPES.register("telescopic_boom", () -> BlockEntityType.Builder.of(
            dev.rawrland.constructionsite.content.boom.TelescopicBoomBlockEntity::new,
            java.util.stream.Stream.concat(java.util.Arrays.stream(ModBlocks.DOUBLE_TELESCOPIC_BOOMS.blocks()),
                java.util.Arrays.stream(ModBlocks.TRIPLE_TELESCOPIC_BOOMS.blocks())).toArray(net.minecraft.world.level.block.Block[]::new)
        ).build(null));

    /** The extended part of a standing boom: carries the pass-through shaft on (add-telescopic-boom). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.rawrland.constructionsite.content.boom.BoomExtensionBlockEntity>> BOOM_EXTENSION =
        BLOCK_ENTITY_TYPES.register("telescopic_boom_extension", () -> BlockEntityType.Builder.of(
            dev.rawrland.constructionsite.content.boom.BoomExtensionBlockEntity::new,
            ModBlocks.BOOM_EXTENSION.get()
        ).build(null));

    /** Both hooks, the Release Hook (id auto_hook) and the Crane Hook (add-auto-hook). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.rawrland.constructionsite.content.hook.AutoHookBlockEntity>> AUTO_HOOK =
        BLOCK_ENTITY_TYPES.register("auto_hook", () -> BlockEntityType.Builder.of(
            dev.rawrland.constructionsite.content.hook.AutoHookBlockEntity::new,
            java.util.stream.Stream.concat(java.util.Arrays.stream(ModBlocks.AUTO_HOOKS.blocks()),
                java.util.Arrays.stream(ModBlocks.CRANE_HOOKS.blocks())).toArray(net.minecraft.world.level.block.Block[]::new)
        ).build(null));

    private ModBlockEntities() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITY_TYPES.register(modEventBus);
    }
}

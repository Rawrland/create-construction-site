package dev.rawrland.constructionsite.registry;

import com.simibubi.create.api.contraption.ContraptionType;
import com.simibubi.create.api.registry.CreateRegistries;
import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.content.boom.TelescopeContraption;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** This mod's kinds of Create contraption, in Create's own registry. */
public final class ModContraptionTypes {

    private static final DeferredRegister<ContraptionType> TYPES =
        DeferredRegister.create(CreateRegistries.CONTRAPTION_TYPE, CreateConstructionSite.MODID);

    /** What a telescopic boom moves (add-telescopic-boom). */
    public static final DeferredHolder<ContraptionType, ContraptionType> TELESCOPE =
        TYPES.register("telescope", () -> new ContraptionType(TelescopeContraption::new));

    private ModContraptionTypes() {
    }

    public static void register(IEventBus modEventBus) {
        TYPES.register(modEventBus);
    }
}

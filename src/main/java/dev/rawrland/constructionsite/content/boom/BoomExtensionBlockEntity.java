package dev.rawrland.constructionsite.content.boom;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import dev.rawrland.constructionsite.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;

/**
 * An extension block's part in Create's rotation network: a piece of the pass-through shaft.
 *
 * In a boom section that is its own physics body (rework-boom-physics), it also keeps where its
 * boom's front block is: the boom is on another body, so it cannot be found by looking back along
 * the boom.
 */
public class BoomExtensionBlockEntity extends KineticBlockEntity {

    @Nullable
    private BlockPos boom;

    public BoomExtensionBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BOOM_EXTENSION.get(), pos, state);
    }

    @Nullable
    BlockPos boom() {
        return boom;
    }

    void setBoom(BlockPos boom) {
        this.boom = boom;
        setChanged();
    }

    /** In a section that is its own body: the boom block its shaft is linked to, or null. */
    @Nullable
    private BlockPos link() {
        return boom != null && level != null && level.getBlockEntity(boom) instanceof TelescopicBoomBlockEntity anchor
            ? anchor.linkForSection(worldPosition) : null;
    }

    @Override
    public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        BlockPos link = link();
        if (link != null) {
            neighbours.add(link);
        }
        return super.addPropagationLocations(block, state, neighbours);
    }

    @Override
    public boolean isCustomConnection(KineticBlockEntity other, BlockState state, BlockState otherState) {
        return other.getBlockPos().equals(link()) || super.isCustomConnection(other, state, otherState);
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState stateFrom, BlockState stateTo, BlockPos diff,
                                     boolean connectedViaAxes, boolean connectedViaCogs) {
        return target.getBlockPos().equals(link()) ? 1
            : super.propagateRotationTo(target, stateFrom, stateTo, diff, connectedViaAxes, connectedViaCogs);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (boom != null && !clientPacket) {
            tag.put("Boom", NbtUtils.writeBlockPos(boom));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (!clientPacket) {
            boom = NbtUtils.readBlockPos(tag, "Boom").orElse(null);
        }
    }
}

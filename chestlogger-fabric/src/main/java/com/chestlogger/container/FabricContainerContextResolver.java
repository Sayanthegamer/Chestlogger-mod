package com.chestlogger.container;

import com.chestlogger.event.BlockPosUtil;
import com.chestlogger.mixin.CompoundContainerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Resolves container context metadata for Fabric container interactions,
 * supporting single containers, compound double chests, and automation blocks.
 */
public final class FabricContainerContextResolver {

    private FabricContainerContextResolver() {}

    public static ContainerContext createDoubleChestContext(
            String dimension,
            long packedPos,
            long secondaryPackedPos,
            String name
    ) {
        return new ContainerContext(
                dimension,
                packedPos,
                secondaryPackedPos,
                ContainerType.CHEST,
                name != null ? name : "Large Chest"
        );
    }

    public static ContainerContext createSingleContainerContext(
            String dimension,
            long packedPos,
            ContainerType type,
            String name
    ) {
        return new ContainerContext(
                dimension,
                packedPos,
                null,
                type != null ? type : ContainerType.GENERIC_CONTAINER,
                name != null ? name : "Container"
        );
    }

    public static java.util.List<Long> resolvePositions(long primaryPackedPos, Long secondaryPackedPos) {
        if (secondaryPackedPos != null) {
            return java.util.List.of(primaryPackedPos, secondaryPackedPos);
        }
        return java.util.List.of(primaryPackedPos);
    }


    /**
     * Resolves the ContainerContext from an opened menu and player state.
     */
    public static ContainerContext resolveContext(ServerPlayer player, MenuProvider menuProvider) {
        if (player == null) {
            return null;
        }

        String dimKey = player.level().dimension().identifier().toString();
        AbstractContainerMenu menu = player.containerMenu;

        if (menu != null && !menu.slots.isEmpty()) {
            Slot firstSlot = menu.slots.get(0);
            Container container = firstSlot.container;

            if (container instanceof CompoundContainer compoundContainer) {
                if (compoundContainer instanceof CompoundContainerAccessor acc) {
                    Container c1 = acc.chestlogger$getContainer1();
                    Container c2 = acc.chestlogger$getContainer2();

                    BlockPos p1 = (c1 instanceof BlockEntity be1) ? be1.getBlockPos() : null;
                    BlockPos p2 = (c2 instanceof BlockEntity be2) ? be2.getBlockPos() : null;

                    if (p1 != null) {
                        long packed1 = BlockPosUtil.pack(p1.getX(), p1.getY(), p1.getZ());
                        Long packed2 = (p2 != null) ? BlockPosUtil.pack(p2.getX(), p2.getY(), p2.getZ()) : null;
                        String dim = (c1 instanceof BlockEntity be1 && be1.getLevel() != null)
                                ? be1.getLevel().dimension().identifier().toString()
                                : dimKey;
                        String displayName = (menuProvider != null)
                                ? menuProvider.getDisplayName().getString()
                                : "Large Chest";
                        return new ContainerContext(dim, packed1, packed2, ContainerType.CHEST, displayName);
                    }
                }
            } else if (container instanceof BlockEntity blockEntity) {
                return resolveBlockEntityContext(blockEntity, dimKey, menuProvider);
            }
        }

        if (menuProvider instanceof BlockEntity blockEntity) {
            return resolveBlockEntityContext(blockEntity, dimKey, menuProvider);
        }

        return null;
    }

    private static ContainerContext resolveBlockEntityContext(
            BlockEntity blockEntity,
            String defaultDimension,
            MenuProvider menuProvider
    ) {
        BlockPos pos = blockEntity.getBlockPos();
        long packedPos = BlockPosUtil.pack(pos.getX(), pos.getY(), pos.getZ());
        Long secondaryPackedPos = null;

        if (blockEntity instanceof ChestBlockEntity chest) {
            BlockState state = chest.getBlockState();
            if (state.getBlock() instanceof ChestBlock) {
                ChestType chestType = state.getValue(ChestBlock.TYPE);
                if (chestType != ChestType.SINGLE) {
                    Direction connectedDir = ChestBlock.getConnectedDirection(state);
                    BlockPos partnerPos = pos.relative(connectedDir);
                    secondaryPackedPos = BlockPosUtil.pack(partnerPos.getX(), partnerPos.getY(), partnerPos.getZ());
                }
            }
        }

        ContainerType type = ContainerTracker.resolveType(blockEntity);
        String dim = (blockEntity.getLevel() != null)
                ? blockEntity.getLevel().dimension().identifier().toString()
                : defaultDimension;
        String displayName = (menuProvider != null)
                ? menuProvider.getDisplayName().getString()
                : blockEntity.getBlockState().getBlock().getName().getString();

        return new ContainerContext(dim, packedPos, secondaryPackedPos, type, displayName);
    }
}

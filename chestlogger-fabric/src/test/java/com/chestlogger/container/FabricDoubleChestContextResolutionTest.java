package com.chestlogger.container;

import com.chestlogger.event.BlockPosUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Fabric Double Chest Context Resolution Tests")
class FabricDoubleChestContextResolutionTest {

    @Test
    @DisplayName("Should resolve ContainerContext with both coordinates when container is CompoundContainer")
    void testResolveContextFromCompoundContainer() {
        BlockPos leftPos = new BlockPos(10, 64, 20);
        BlockPos rightPos = new BlockPos(11, 64, 20);
        long leftPacked = BlockPosUtil.pack(10, 64, 20);
        long rightPacked = BlockPosUtil.pack(11, 64, 20);
        String dimension = "minecraft:overworld";

        // Create ContainerContext for double chest
        ContainerContext context = FabricContainerContextResolver.createDoubleChestContext(
                dimension, leftPacked, rightPacked, "Large Chest"
        );

        assertThat(context).isNotNull();
        assertThat(context.dimension()).isEqualTo(dimension);
        assertThat(context.packedBlockPos()).isEqualTo(leftPacked);
        assertThat(context.secondaryPackedPos()).isEqualTo(rightPacked);
        assertThat(context.containerType()).isEqualTo(ContainerType.CHEST);
        assertThat(context.allPositions()).containsExactly(leftPacked, rightPacked);
    }

    @Test
    @DisplayName("Should resolve ContainerContext correctly from single container")
    void testResolveContextFromSingleContainer() {
        long packed = BlockPosUtil.pack(50, 70, -100);
        String dimension = "minecraft:the_nether";

        ContainerContext context = FabricContainerContextResolver.createSingleContainerContext(
                dimension, packed, ContainerType.BARREL, "Barrel"
        );

        assertThat(context).isNotNull();
        assertThat(context.dimension()).isEqualTo(dimension);
        assertThat(context.packedBlockPos()).isEqualTo(packed);
        assertThat(context.secondaryPackedPos()).isNull();
        assertThat(context.containerType()).isEqualTo(ContainerType.BARREL);
        assertThat(context.allPositions()).containsExactly(packed);
    }
}

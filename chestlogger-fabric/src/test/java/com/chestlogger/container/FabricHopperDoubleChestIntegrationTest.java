package com.chestlogger.container;

import com.chestlogger.event.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Fabric Hopper Double Chest Integration Tests")
class FabricHopperDoubleChestIntegrationTest {

    @Test
    @DisplayName("Should attribute hopper transfer to the exact physical half without duplicating records")
    void testHopperTransferLogsBothHalves() {
        TransactionEventQueue queue = new TransactionEventQueue(100);
        ContainerTracker tracker = new ContainerTracker(queue, 1L);

        long leftPos = BlockPosUtil.pack(100, 64, 200);
        long rightPos = BlockPosUtil.pack(101, 64, 200);
        String dimension = "minecraft:overworld";

        ContainerContext context = FabricContainerContextResolver.createDoubleChestContext(dimension, leftPos, rightPos, "Large Chest");

        ContainerSnapshot pre = new ContainerSnapshot(54);
        pre.setSlot(0, "minecraft:iron_ingot", 10, 0L);

        ContainerSnapshot post = new ContainerSnapshot(54);
        post.setSlot(0, "minecraft:iron_ingot", 9, 0L);

        // Record transfer using double chest context
        tracker.processTransaction(
                pre, post, ActionType.HOPPER_EXTRACT, ActorType.HOPPER_BLOCK,
                null, "hopper", context
        );

        // Exactly 1 record created for left half, no duplicate created for right half
        assertThat(queue.getDepth()).isEqualTo(1);

        List<TransactionLogEntry> drained = new ArrayList<>();
        queue.drain(drained, 1);

        assertThat(drained).hasSize(1);
        assertThat(drained.get(0).packedBlockPos()).isEqualTo(leftPos);
        assertThat(drained.get(0).deltas().get(0).deltaQuantity()).isEqualTo(-1);
    }

    @Test
    @DisplayName("Should resolve both positions for double chest and single position for single container")
    void testResolveContainerPositions() {
        long p1 = BlockPosUtil.pack(10, 64, 10);
        long p2 = BlockPosUtil.pack(11, 64, 10);

        List<Long> doublePositions = FabricContainerContextResolver.resolvePositions(p1, p2);
        assertThat(doublePositions).containsExactly(p1, p2);

        List<Long> singlePositions = FabricContainerContextResolver.resolvePositions(p1, null);
        assertThat(singlePositions).containsExactly(p1);
    }
}

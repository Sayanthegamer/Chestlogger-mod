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
    @DisplayName("Should generate dual transaction records for both double chest halves on hopper transfer")
    void testHopperTransferLogsBothHalves() {
        TransactionEventQueue queue = new TransactionEventQueue(100);
        ContainerTracker tracker = new ContainerTracker(queue, 1L);

        long leftPos = BlockPosUtil.pack(100, 64, 200);
        long rightPos = BlockPosUtil.pack(101, 64, 200);
        List<Long> targetPositions = List.of(leftPos, rightPos);
        String dimension = "minecraft:overworld";

        ContainerSnapshot pre = new ContainerSnapshot(54);
        pre.setSlot(0, "minecraft:iron_ingot", 10, 0L);

        ContainerSnapshot post = new ContainerSnapshot(54);
        post.setSlot(0, "minecraft:iron_ingot", 9, 0L);

        // Record transfer for all target positions
        for (Long pos : targetPositions) {
            tracker.processTransaction(
                    pre, post, ActionType.HOPPER_EXTRACT, ActorType.HOPPER_BLOCK,
                    null, "hopper", dimension, pos
            );
        }

        assertThat(queue.getDepth()).isEqualTo(2);

        List<TransactionLogEntry> drained = new ArrayList<>();
        queue.drain(drained, 2);

        assertThat(drained).hasSize(2);
        assertThat(drained.get(0).packedBlockPos()).isEqualTo(leftPos);
        assertThat(drained.get(1).packedBlockPos()).isEqualTo(rightPos);
        assertThat(drained.get(0).deltas().get(0).deltaQuantity()).isEqualTo(-1);
        assertThat(drained.get(1).deltas().get(0).deltaQuantity()).isEqualTo(-1);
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

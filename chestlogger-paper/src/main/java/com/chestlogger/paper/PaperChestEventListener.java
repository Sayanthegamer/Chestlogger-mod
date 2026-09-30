package com.chestlogger.paper;

import com.chestlogger.container.SlotSnapshot;
import com.chestlogger.event.ActionType;
import com.chestlogger.event.ActorType;
import com.chestlogger.event.BlockPosUtil;
import com.chestlogger.event.SlotDelta;
import com.chestlogger.event.TransactionEventQueue;
import com.chestlogger.event.TransactionLogEntry;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * High-performance Paper event listener intercepting container interactions.
 * Converts Bukkit inventory events into immutable TransactionLogEntry records and offers
 * them directly to the TransactionEventQueue without disk I/O or main-thread locking.
 */
public final class PaperChestEventListener implements Listener {

    private final Plugin plugin;
    private final TransactionEventQueue eventQueue;
    private final AtomicLong sequenceGenerator;

    public PaperChestEventListener(Plugin plugin, TransactionEventQueue eventQueue, AtomicLong sequenceGenerator) {
        this.plugin = Objects.requireNonNull(plugin, "plugin cannot be null");
        this.eventQueue = Objects.requireNonNull(eventQueue, "eventQueue cannot be null");
        this.sequenceGenerator = Objects.requireNonNull(sequenceGenerator, "sequenceGenerator cannot be null");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        List<Location> locs = getInventoryLocations(event.getInventory());
        if (locs.isEmpty()) return;

        HumanEntity player = event.getPlayer();
        UUID txId = UUID.randomUUID();
        long now = System.currentTimeMillis();

        for (Location loc : locs) {
            if (loc == null || loc.getWorld() == null) continue;
            long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String dim = loc.getWorld().getName();

            TransactionLogEntry entry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    now,
                    txId,
                    ActionType.CONTAINER_OPEN,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    dim,
                    pos,
                    List.of()
            );
            eventQueue.offer(entry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClose(InventoryCloseEvent event) {
        List<Location> locs = getInventoryLocations(event.getInventory());
        if (locs.isEmpty()) return;

        HumanEntity player = event.getPlayer();
        UUID txId = UUID.randomUUID();
        long now = System.currentTimeMillis();

        for (Location loc : locs) {
            if (loc == null || loc.getWorld() == null) continue;
            long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String dim = loc.getWorld().getName();

            TransactionLogEntry entry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    now,
                    txId,
                    ActionType.CONTAINER_CLOSE,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    dim,
                    pos,
                    List.of()
            );
            eventQueue.offer(entry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInv = event.getView().getTopInventory();
        List<Location> locs = getInventoryLocations(topInv);
        if (locs.isEmpty()) return;

        List<SlotSnapshot> beforeSlots = snapshotInventorySlots(topInv);
        HumanEntity player = event.getWhoClicked();
        ActionType actionType = mapClickAction(event.getAction(), event.getClick());

        // Run post-tick snapshot comparison to capture exact item changes across multiple slots
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            List<SlotSnapshot> afterSlots = snapshotInventorySlots(topInv);
            List<SlotDelta> deltas = PaperInventoryDeltaCalculator.calculateSlotDiff(beforeSlots, afterSlots);
            recordTransaction(locs, actionType, player, deltas);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory topInv = event.getView().getTopInventory();
        List<Location> locs = getInventoryLocations(topInv);
        if (locs.isEmpty()) return;

        List<SlotSnapshot> beforeSlots = snapshotInventorySlots(topInv);
        HumanEntity player = event.getWhoClicked();

        plugin.getServer().getScheduler().runTask(plugin, () -> {
            List<SlotSnapshot> afterSlots = snapshotInventorySlots(topInv);
            List<SlotDelta> deltas = PaperInventoryDeltaCalculator.calculateSlotDiff(beforeSlots, afterSlots);
            recordTransaction(locs, ActionType.PLACE, player, deltas);
        });
    }

    private void recordTransaction(
            List<Location> locs,
            ActionType actionType,
            HumanEntity player,
            List<SlotDelta> deltas
    ) {
        if (locs == null || locs.isEmpty() || deltas == null || deltas.isEmpty()) return;

        UUID txId = UUID.randomUUID();
        long now = System.currentTimeMillis();

        if (locs.size() == 1) {
            Location loc = locs.get(0);
            if (loc != null && loc.getWorld() != null) {
                long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
                TransactionLogEntry entry = new TransactionLogEntry(
                        sequenceGenerator.incrementAndGet(),
                        now,
                        txId,
                        actionType,
                        ActorType.PLAYER,
                        player.getUniqueId(),
                        player.getName(),
                        loc.getWorld().getName(),
                        pos,
                        deltas
                );
                eventQueue.offer(entry);
            }
            return;
        }

        // Double container: partition deltas between primary half (slots 0..26) and secondary half (slots 27..53)
        List<SlotDelta> primaryDeltas = new ArrayList<>();
        List<SlotDelta> secondaryDeltas = new ArrayList<>();
        for (SlotDelta delta : deltas) {
            if (delta.slotIndex() < 27) {
                primaryDeltas.add(delta);
            } else {
                secondaryDeltas.add(delta);
            }
        }

        Location loc1 = locs.get(0);
        Location loc2 = locs.get(1);

        if (!primaryDeltas.isEmpty() && loc1 != null && loc1.getWorld() != null) {
            long pos1 = BlockPosUtil.pack(loc1.getBlockX(), loc1.getBlockY(), loc1.getBlockZ());
            TransactionLogEntry entry1 = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    now,
                    txId,
                    actionType,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    loc1.getWorld().getName(),
                    pos1,
                    primaryDeltas
            );
            eventQueue.offer(entry1);
        }

        if (!secondaryDeltas.isEmpty() && loc2 != null && loc2.getWorld() != null) {
            long pos2 = BlockPosUtil.pack(loc2.getBlockX(), loc2.getBlockY(), loc2.getBlockZ());
            TransactionLogEntry entry2 = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    now,
                    txId,
                    actionType,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    loc2.getWorld().getName(),
                    pos2,
                    secondaryDeltas
            );
            eventQueue.offer(entry2);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        Location sourceLoc = getInventoryLocation(event.getSource());
        Location destLoc = getInventoryLocation(event.getDestination());
        ItemStack movedItem = event.getItem();

        if (movedItem.getType().isAir() || movedItem.getAmount() <= 0) {
            return;
        }

        String itemId = PaperRollbackExecutor.resolveItemId(movedItem.getType());
        int qty = movedItem.getAmount();

        // Source extraction log
        if (sourceLoc != null && sourceLoc.getWorld() != null) {
            long sourcePos = BlockPosUtil.pack(sourceLoc.getBlockX(), sourceLoc.getBlockY(), sourceLoc.getBlockZ());
            SlotDelta extractDelta = new SlotDelta(0, itemId, -qty, qty, 0, 0L);
            TransactionLogEntry sourceEntry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    System.currentTimeMillis(),
                    UUID.randomUUID(),
                    ActionType.HOPPER_EXTRACT,
                    ActorType.HOPPER_BLOCK,
                    null,
                    "Hopper",
                    sourceLoc.getWorld().getName(),
                    sourcePos,
                    List.of(extractDelta)
            );
            eventQueue.offer(sourceEntry);
        }

        // Destination insertion log
        if (destLoc != null && destLoc.getWorld() != null) {
            long destPos = BlockPosUtil.pack(destLoc.getBlockX(), destLoc.getBlockY(), destLoc.getBlockZ());
            SlotDelta insertDelta = new SlotDelta(0, itemId, qty, 0, qty, 0L);
            TransactionLogEntry destEntry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    System.currentTimeMillis(),
                    UUID.randomUUID(),
                    ActionType.HOPPER_INSERT,
                    ActorType.HOPPER_BLOCK,
                    null,
                    "Hopper",
                    destLoc.getWorld().getName(),
                    destPos,
                    List.of(insertDelta)
            );
            eventQueue.offer(destEntry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        BlockState state = block.getState();
        if (state instanceof Container container) {
            Location loc = block.getLocation();
            long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String dim = loc.getWorld() != null ? loc.getWorld().getName() : "minecraft:overworld";
            Player player = event.getPlayer();

            List<SlotDelta> deltas = new ArrayList<>();
            Inventory inv = container.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (stack != null && !stack.getType().isAir()) {
                    deltas.add(new SlotDelta(
                            i,
                            PaperRollbackExecutor.resolveItemId(stack.getType()),
                            -stack.getAmount(),
                            stack.getAmount(),
                            0,
                            0L
                    ));
                }
            }

            TransactionLogEntry entry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    System.currentTimeMillis(),
                    UUID.randomUUID(),
                    ActionType.CONTAINER_BREAK,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    dim,
                    pos,
                    deltas
            );
            eventQueue.offer(entry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        BlockState state = block.getState();
        if (state instanceof Container container) {
            Location loc = block.getLocation();
            long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String dim = loc.getWorld() != null ? loc.getWorld().getName() : "minecraft:overworld";
            Player player = event.getPlayer();

            List<SlotDelta> deltas = new ArrayList<>();
            Inventory inv = container.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (stack != null && !stack.getType().isAir()) {
                    deltas.add(new SlotDelta(
                            i,
                            PaperRollbackExecutor.resolveItemId(stack.getType()),
                            stack.getAmount(),
                            0,
                            stack.getAmount(),
                            0L
                    ));
                }
            }

            TransactionLogEntry entry = new TransactionLogEntry(
                    sequenceGenerator.incrementAndGet(),
                    System.currentTimeMillis(),
                    UUID.randomUUID(),
                    ActionType.CONTAINER_PLACE,
                    ActorType.PLAYER,
                    player.getUniqueId(),
                    player.getName(),
                    dim,
                    pos,
                    deltas
            );
            eventQueue.offer(entry);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDispense(org.bukkit.event.block.BlockDispenseEvent event) {
        Block block = event.getBlock();
        ItemStack item = event.getItem();
        if (item.getType().isAir() || item.getAmount() <= 0) return;

        Location loc = block.getLocation();
        long pos = BlockPosUtil.pack(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        String dim = loc.getWorld() != null ? loc.getWorld().getName() : "minecraft:overworld";
        String itemId = PaperRollbackExecutor.resolveItemId(item.getType());

        SlotDelta delta = new SlotDelta(0, itemId, -item.getAmount(), item.getAmount(), 0, 0L);
        TransactionLogEntry entry = new TransactionLogEntry(
                sequenceGenerator.incrementAndGet(),
                System.currentTimeMillis(),
                UUID.randomUUID(),
                ActionType.DROP_FROM_SLOT,
                ActorType.DROPPER_DISPENSER,
                null,
                block.getType().name(),
                dim,
                pos,
                List.of(delta)
        );
        eventQueue.offer(entry);
    }

    private static List<Location> getInventoryLocations(Inventory inventory) {
        if (inventory == null) return List.of();
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof org.bukkit.block.DoubleChest doubleChest) {
            List<Location> locs = new ArrayList<>(2);
            if (doubleChest.getLeftSide() instanceof BlockState leftState) {
                locs.add(leftState.getLocation());
            } else if (doubleChest.getLeftSide() instanceof InventoryHolder leftHolder && leftHolder instanceof BlockState leftHolderState) {
                locs.add(leftHolderState.getLocation());
            }

            if (doubleChest.getRightSide() instanceof BlockState rightState) {
                locs.add(rightState.getLocation());
            } else if (doubleChest.getRightSide() instanceof InventoryHolder rightHolder && rightHolder instanceof BlockState rightHolderState) {
                locs.add(rightHolderState.getLocation());
            }

            if (locs.isEmpty()) {
                Location loc = doubleChest.getLocation();
                if (loc != null) locs.add(loc);
            }
            return locs;
        } else if (holder instanceof Container container) {
            return List.of(container.getLocation());
        } else if (holder instanceof BlockState blockState) {
            return List.of(blockState.getLocation());
        }
        Location loc = inventory.getLocation();
        return loc != null ? List.of(loc) : List.of();
    }

    private static Location getInventoryLocation(Inventory inventory) {
        List<Location> locs = getInventoryLocations(inventory);
        return locs.isEmpty() ? null : locs.get(0);
    }

    private static List<SlotSnapshot> snapshotInventorySlots(Inventory inventory) {
        if (inventory == null) return List.of();
        List<SlotSnapshot> snapshots = new ArrayList<>(inventory.getSize());
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack != null && !stack.getType().isAir()) {
                snapshots.add(new SlotSnapshot(i, PaperRollbackExecutor.resolveItemId(stack.getType()), stack.getAmount(), 0L));
            } else {
                snapshots.add(new SlotSnapshot(i, "", 0, 0L));
            }
        }
        return snapshots;
    }

    private static ActionType mapClickAction(InventoryAction action, ClickType click) {
        if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            return ActionType.SHIFT_CLICK_EXTRACT;
        }
        if (click == ClickType.DOUBLE_CLICK) {
            return ActionType.DOUBLE_CLICK_COLLECT;
        }
        if (click == ClickType.NUMBER_KEY) {
            return ActionType.HOTBAR_SWAP;
        }
        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            return ActionType.DROP_FROM_SLOT;
        }
        return switch (action) {
            case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE -> ActionType.PICKUP;
            case PLACE_ALL, PLACE_SOME, PLACE_ONE -> ActionType.PLACE;
            case SWAP_WITH_CURSOR -> ActionType.PICKUP;
            case MOVE_TO_OTHER_INVENTORY -> ActionType.SHIFT_CLICK_EXTRACT;
            case HOTBAR_SWAP, HOTBAR_MOVE_AND_READD -> ActionType.HOTBAR_SWAP;
            case COLLECT_TO_CURSOR -> ActionType.DOUBLE_CLICK_COLLECT;
            default -> ActionType.PICKUP;
        };
    }
}

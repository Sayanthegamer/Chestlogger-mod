# Specification: Fix Double Chest Transaction Logging & Air Display Bug

## 1. Overview
When players interact with Double Chests (54 slots) or when automated hoppers transfer items into/from double chests, transactions are either omitted completely or recorded with empty deltas, causing the log viewer and `/chestlog inspect` to list `minecraft:air` with 0 delta instead of logging the actual item transactions. 

This bug fix corrects container menu context resolution for combined double chests (`CompoundContainer`) on Fabric, ensures hopper automation events are dual-logged across both linked block coordinates, verifies Paper double chest event interception, and guarantees that inspection views accurately display 54-slot transactions without fallback `air` artifacts.

---

## 2. Root Cause Analysis
1. **Fabric Menu Provider Resolution Failure**: In `ServerPlayerMixin.openMenu`, the container context injection relies on `menuProvider instanceof BlockEntity`. For vanilla double chests, `ChestBlock.getMenuProvider` returns an anonymous `MenuProvider` (wrapped via `DoubleBlockCombiner` / `CHEST_COMBINER`), not a `BlockEntity`. As a result, `chestlogger$context` is never initialized on the `AbstractContainerMenu`.
2. **Missing Delta Tracking on Clicks**: Because `chestlogger$context` is `null`, `AbstractContainerMenuMixin` skips pre- and post-snapshotting on all slot clicks (`clicked` method), leaving double chest interactions completely unrecorded.
3. **Empty Delta Fallback Display**: `QuerySessionManager` falls back to inserting a neutral `minecraft:air` display record whenever an event has empty deltas (e.g. `CONTAINER_OPEN`/`CONTAINER_CLOSE` or missing delta data), making it appear as though only "air" is logged.
4. **Hopper Automation Asymmetry**: In `HopperBlockEntityMixin`, `CompoundContainer` transfers only resolve `container1` (the primary half) rather than publishing transaction logs to both block coordinates (`container1` and `container2`).

---

## 3. Functional Requirements

### FR-1: Robust Container Context Resolution for Double Chests (`chestlogger-fabric`)
- Update `ServerPlayerMixin` to inspect `player.containerMenu.slots` and `MenuContainerAccessor` upon menu open:
  - If the menu's container is a `CompoundContainer`, extract `container1` and `container2` using `CompoundContainerAccessor`.
  - Resolve both primary (`container1`) and secondary (`container2`) packed block coordinates and level dimension.
  - Set `ContainerContext` with `ContainerType.CHEST`, dimension, primary packed pos, secondary packed pos, and display name.
  - Fall back gracefully to `BlockEntity` checking for single containers (chests, barrels, shulker boxes, hoppers).

### FR-2: 54-Slot Transaction Diffing & Dual-Block Logging (`chestlogger-fabric`)
- Ensure `AbstractContainerMenuMixin` correctly captures 54-slot `ContainerSnapshot` from `CompoundContainer` before and after click execution.
- Ensure `AbstractContainerMenuMixin` publishes transaction logs for all associated coordinates (`allPositions()`).
- Verify slot boundaries (0–26 left half, 27–53 right half) are preserved across shift-clicks, hotbar swaps, pickups, places, and drag splits.

### FR-3: Double Chest Hopper Automation Dual-Coordinate Logging (`chestlogger-fabric`)
- Update `HopperBlockEntityMixin.recordTransfer` when handling `CompoundContainer`:
  - Resolve coordinates for both `container1` and `container2` block entities.
  - Record transaction events for both linked block positions so inspecting either half reveals the hopper activity.

### FR-4: Inspection & Display Record Parity (`chestlogger-common` / `chestlogger-paper`)
- Ensure `QuerySessionManager`, `ChestLogScreen`, `PaperChestHistoryView`, and `/chestlog inspect` properly display real item deltas for double chests without generating spurious `minecraft:air` placeholder rows when transactions contain valid slot deltas.
- Audit Paper's `PaperChestEventListener` to confirm double chest event interception (`DoubleChest` / `DoubleChestInventory`) logs to both halves consistently.

---

## 4. Non-Functional Requirements & Performance
- **Zero Overhead / Allocation Safety**: Context resolution on container open occurs in O(1) time without reflection or heavy allocations.
- **Thread Safety**: Snapshot diffing and event queuing remain strictly non-blocking for the server main thread.
- **Cross-Platform Compatibility**: Full parity across Fabric 26.2 (Java 25) and Paper 26.2.

---

## 5. Acceptance Criteria
- [ ] Opening and modifying items in a double chest on Fabric records all player transactions (pickup, place, shift-click, swap, drag).
- [ ] Inspecting either the left half or right half of a double chest shows the correct item IDs, slot numbers (0–53), and deltas (+/- count), and NOT `minecraft:air`.
- [ ] Hopper insertion into or extraction from a double chest logs transactions under both physical block coordinates.
- [ ] Paper 26.2 double chest logging verified with full test coverage.
- [ ] 100% test pass rate across `:chestlogger-common`, `:chestlogger-fabric`, and `:chestlogger-paper`.

---

## 6. Out of Scope
- Modifying binary log disk storage format (already supports 54-slot snapshots and dual coordinates).
- Web UI architecture changes (already supports 54-slot rendering).

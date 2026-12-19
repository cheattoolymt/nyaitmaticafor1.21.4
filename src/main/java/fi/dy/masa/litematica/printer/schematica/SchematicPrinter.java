package fi.dy.masa.litematica.printer.schematica;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.*;
import net.minecraft.block.entity.CommandBlockBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateCommandBlockC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import fi.dy.masa.litematica.Litematica;
import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.util.PasteNbtBehavior;
import fi.dy.masa.litematica.materials.MaterialCache;
import fi.dy.masa.litematica.printer.PrinterConfig;
import fi.dy.masa.litematica.printer.PrinterSchematic;
import fi.dy.masa.malilib.util.IntBoundingBox;

/** Port of Nyaitmatica 0.20's Schematica printer. See licenses/Schematica-MIT.txt. */
public class SchematicPrinter {
    public static final SchematicPrinter INSTANCE = new SchematicPrinter();

    private final MinecraftClient minecraft = MinecraftClient.getInstance();

    private boolean isPrinting = false;

    private PrinterSchematic schematic = null;
    private final Set<BlockPos> pendingSupportUpdates = new HashSet<>();
    private final HashMap<BlockPos, Byte> timeout = new HashMap<>();
    private final Map<BlockPos, Integer> syncBlacklist = new HashMap<>();
    @Nullable private BlockPos editingSign;

    public boolean togglePrinting() {
        this.isPrinting = !this.isPrinting && this.schematic != null;
        return this.isPrinting;
    }

    public boolean isPrinting() {
        return this.isPrinting;
    }

    public void setPrinting(final boolean isPrinting) {
        this.isPrinting = isPrinting;
    }

    public PrinterSchematic getSchematic() {
        return this.schematic;
    }

    public void setSchematic(final PrinterSchematic schematic) {
        this.isPrinting = false;
        this.schematic = schematic;
        refresh();
    }

    public void refresh() {
        this.editingSign = null;
        this.timeout.clear();
        this.syncBlacklist.clear();
    }

    public void resetPendingSupportUpdates() {
        this.pendingSupportUpdates.clear();
    }

    public void onServerBlockUpdate(final BlockPos pos) {
        this.pendingSupportUpdates.remove(pos);
    }

    public void onClientChunkUnload(final int x, final int z) {
        this.pendingSupportUpdates.removeIf(pos -> (pos.getX() >> 4) == x && (pos.getZ() >> 4) == z);
    }

    public boolean print(final ClientWorld world, final ClientPlayerEntity player, final Vec3d playerPosition) {
        final double dX = playerPosition.x - this.schematic.getOrigin().getX();
        final double dY = playerPosition.y - this.schematic.getOrigin().getY();
        final double dZ = playerPosition.z - this.schematic.getOrigin().getZ();
        final int x = (int) Math.floor(dX);
        final int y = (int) Math.floor(dY);
        final int z = (int) Math.floor(dZ);
        final int range = PrinterConfig.PLACE_DISTANCE.getIntegerValue();

        final int minX = Math.max(0, x - range);
        final int maxX = Math.min(this.schematic.getWidth() - 1, x + range);
        final int minY = Math.max(0, y - range);
        final int maxY = Math.min(this.schematic.getHeight() - 1, y + range);
        final int minZ = Math.max(0, z - range);
        final int maxZ = Math.min(this.schematic.getLength() - 1, z + range);

        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return false;
        }

        final int slot = player.getInventory().selectedSlot;
        final PlayerInput input = player.input.playerInput;

        final IntBoundingBox bounds = this.schematic.clampToLayers(minX, minY, minZ, maxX, maxY, maxZ);
        if (bounds == null) {
            return false;
        }
        this.schematic.prepareChunks(world, bounds);

        double reach = player.getBlockInteractionRange() - 0.1;
        try {
            // Keep the original X-fastest, then Z, then Y order, even below Y = 0.
            BlockPos origin = schematic.getOrigin();
            for (int iy = bounds.minY; iy <= bounds.maxY; iy++) {
                for (int iz = bounds.minZ; iz <= bounds.maxZ; iz++) {
                    for (int ix = bounds.minX; ix <= bounds.maxX; ix++) {
                        BlockPos pos = origin.add(ix, iy, iz);
                        if (pos.getSquaredDistanceFromCenter(playerPosition.x, playerPosition.y, playerPosition.z) <= reach * reach &&
                                schematic.contains(pos) && placeBlock(world, player, pos)) return true;
                    }
                }
            }
            return true;
        } catch (RuntimeException e) {
            Litematica.LOGGER.error("Printer stopped during placement", e);
            setPrinting(false);
            return false;
        } finally {
            player.getInventory().setSelectedSlot(slot);
            if (player.input.playerInput != input) {
                player.input.playerInput = input;
                player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.RELEASE_SHIFT_KEY));
            }
        }
    }

    public boolean hasPendingSupports() {
        return !pendingSupportUpdates.isEmpty();
    }

    private boolean placeBlock(ClientWorld world, ClientPlayerEntity player, BlockPos pos) {
        byte remaining = timeout.getOrDefault(pos, (byte) 0);
        if (remaining > 0) {
            if (remaining == 1) timeout.remove(pos);
            else timeout.put(pos, (byte) (remaining - 1));
            return false;
        }

        World source = schematic.getWorld();
        BlockState wanted = source.getBlockState(pos);
        BlockState actual = world.getBlockState(pos);
        if (PlacementRegistry.samePlacement(wanted, actual)) {
            return syncCommandBlock(player, source, world, pos, wanted);
        }

        if (PrinterConfig.DESTROY_BLOCKS.getBooleanValue() && !actual.isAir() && player.isCreative()) {
            if (minecraft.interactionManager.attackBlock(pos, Direction.DOWN)) {
                markTimeout(pos);
                return !PrinterConfig.DESTROY_INSTANTLY.getBooleanValue();
            }
            return false;
        }
        if (wanted.isAir() || !actual.isReplaceable()) return false;
        if (wanted.getBlock() instanceof FallingBlock && !hasStableSupport(world, pos)) return false;

        ItemStack stack = MaterialCache.getInstance().getRequiredBuildItemForState(wanted, source, pos);
        if (stack.isEmpty()) return false;
        BlockHitResult hit = PlacementRegistry.findHit(world, player, pos, wanted, stack);
        if (hit == null || !swapToItem(player, stack, PlacementRegistry.doubleSlab(wanted) ? 2 : 1)) return false;
        PlayerInput input = player.input.playerInput;
        if (!input.sneak()) {
            player.input.playerInput = new PlayerInput(input.forward(), input.backward(), input.left(), input.right(),
                    input.jump(), true, input.sprint());
            player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.PRESS_SHIFT_KEY));
        }
        if (!click(player, hit)) return false;
        BlockState placed = world.getBlockState(pos);
        if (placed != actual) pendingSupportUpdates.add(pos);
        markTimeout(pos);
        if (PlacementRegistry.doubleSlab(wanted) && placed.isOf(wanted.getBlock()) && !PlacementRegistry.doubleSlab(placed)) {
            Direction face = placed.get(SlabBlock.TYPE) == SlabType.BOTTOM ? Direction.UP : Direction.DOWN;
            click(player, new BlockHitResult(Vec3d.ofCenter(pos), face, pos, false));
        }
        if (wanted.getBlock() instanceof AbstractSignBlock) {
            editingSign = pos;
            return true;
        }
        return !PrinterConfig.PLACE_INSTANTLY.getBooleanValue();
    }

    private boolean click(ClientPlayerEntity player, BlockHitResult hit) {
        if (!minecraft.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit).isAccepted()) return false;
        player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    // Fill the vanilla editor only for a sign placed by this printer, using the selected placement.
    public boolean fillSign(SignBlockEntity sign, String[] lines, boolean front) {
        if (!isPrinting || !sign.getPos().equals(editingSign) || schematic == null) return false;
        editingSign = null;
        if (!(schematic.getWorld().getBlockEntity(sign.getPos()) instanceof SignBlockEntity target)) return false;
        for (int i = 0; i < lines.length; i++) lines[i] = target.getText(front).getMessage(i, false).getString();
        return true;
    }

    private boolean syncCommandBlock(ClientPlayerEntity player, World source, World world, BlockPos pos, BlockState state) {
        // A schematic can contain commands. Respect the user's NBT restore opt-in.
        if (!state.isOf(Blocks.COMMAND_BLOCK) || !player.isCreativeLevelTwoOp() ||
                Configs.Generic.PASTE_NBT_BEHAVIOR.getOptionListValue() == PasteNbtBehavior.NONE ||
                syncBlacklist.getOrDefault(pos, 0) >= 10) return false;
        markTimeout(pos);
        if (source.getBlockEntity(pos) instanceof CommandBlockBlockEntity target &&
                world.getBlockEntity(pos) instanceof CommandBlockBlockEntity actual) {
            String text = target.getCommandExecutor().getCommand();
            if (!text.equals(actual.getCommandExecutor().getCommand())) {
                player.networkHandler.sendPacket(new UpdateCommandBlockC2SPacket(pos, text, actual.getCommandBlockType(),
                        actual.getCommandExecutor().shouldTrackOutput(), actual.isConditionalCommandBlock(), actual.isAuto()));
                syncBlacklist.merge(pos, 1, Integer::sum);
                return true;
            }
        }
        return false;
    }

    private boolean hasStableSupport(ClientWorld world, BlockPos pos) {
        for (BlockPos support = pos.down(); support.getY() >= world.getBottomY(); support = support.down()) {
            if (!world.isChunkLoaded(support) || pendingSupportUpdates.contains(support)) return false;
            BlockState state = world.getBlockState(support);
            if (FallingBlock.canFallThrough(state) || state.isReplaceable()) return false;
            if (!(state.getBlock() instanceof FallingBlock)) return true;
        }
        return false;
    }

    private void markTimeout(BlockPos pos) {
        int passes = PrinterConfig.TIMEOUT.getIntegerValue();
        if (passes > 0) timeout.put(pos, (byte) passes);
    }

    private boolean swapToItem(ClientPlayerEntity player, ItemStack stack, int count) {
        PlayerInventory inventory = player.getInventory();
        int from = -1;
        for (int i = 0; i < PlayerInventory.MAIN_SIZE; ++i) {
            ItemStack candidate = inventory.getStack(i);
            if (candidate.isOf(stack.getItem()) && (player.isCreative() || candidate.getCount() >= count)) {
                from = i;
                break;
            }
        }
        if (PlayerInventory.isValidHotbarIndex(from)) {
            inventory.setSelectedSlot(from);
            return true;
        }
        if (PrinterConfig.SWAP_SLOTS_QUEUE.isEmpty() || (from < 0 && !player.isCreative())) return false;
        int slot = PrinterConfig.SWAP_SLOTS_QUEUE.remove();
        PrinterConfig.SWAP_SLOTS_QUEUE.add(slot);
        if (player.isCreative()) {
            inventory.setStack(slot, stack.copy());
            minecraft.interactionManager.clickCreativeStack(inventory.getStack(slot), 36 + slot);
        } else {
            minecraft.interactionManager.clickSlot(player.playerScreenHandler.syncId, from, slot, SlotActionType.SWAP, player);
        }
        inventory.setSelectedSlot(slot);
        return inventory.getStack(slot).isOf(stack.getItem());
    }
}

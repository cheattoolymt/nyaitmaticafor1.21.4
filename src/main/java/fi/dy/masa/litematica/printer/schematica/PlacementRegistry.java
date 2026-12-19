package fi.dy.masa.litematica.printer.schematica;

import javax.annotation.Nullable;
import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.Property;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.World;

import fi.dy.masa.litematica.mixin.block.PrinterBlockItem;
import fi.dy.masa.litematica.printer.PrinterConfig;

/** Schematica's neighbor ordering, with the 1.21.4 BlockItem handling state prediction. */
final class PlacementRegistry {
    private PlacementRegistry() {}

    static boolean samePlacement(BlockState wanted, BlockState actual) {
        if (wanted == actual) return true;
        if (!actual.isOf(wanted.getBlock())) return false;
        // Only compare structural properties. Neighbor connections, power, note,
        // water and other runtime changes must not cause destructive reprinting.
        for (Property<?> property : wanted.getProperties()) {
            switch (property.getName()) {
                case "facing", "axis", "rotation", "half", "type", "face", "attachment",
                     "part", "hinge", "hanging", "orientation" -> {
                    if (!wanted.get(property).equals(actual.get(property))) return false;
                }
            }
        }
        return true;
    }

    static boolean doubleSlab(BlockState state) {
        return state.getBlock() instanceof SlabBlock && state.get(SlabBlock.TYPE) == SlabType.DOUBLE;
    }

    @Nullable
    static BlockHitResult findHit(World world, ClientPlayerEntity player, BlockPos pos,
                                  BlockState state, ItemStack stack) {
        Block block = state.getBlock();
        if (!(stack.getItem() instanceof BlockItem item) || block instanceof BedBlock ||
                block instanceof AbstractSkullBlock || block instanceof AbstractBannerBlock) return null;

        boolean adjacent = PrinterConfig.PLACE_ADJACENT.getBooleanValue();
        for (Direction direction : Direction.values()) {
            BlockPos support = adjacent ? pos.offset(direction) : pos;
            if (!world.isChunkLoaded(support)) continue;
            BlockState neighbor = world.getBlockState(support);
            if (adjacent && (neighbor.isAir() || neighbor.isReplaceable() || neighbor.getBlock() instanceof FluidBlock)) continue;

            Direction side = direction.getOpposite();
            Vec3d hit = Vec3d.ofCenter(support).offset(side, 0.5);
            BlockHitResult result = checkHit(player, pos, state, stack, item, support, side, hit);
            if (result != null) return result;
            if (side.getAxis().isHorizontal()) {
                // A click on the upper half of a side can yield a top slab/stair/trapdoor.
                result = checkHit(player, pos, state, stack, item, support, side, hit.add(0, 0.25, 0));
                if (result != null) return result;
            }
        }
        return null;
    }

    @Nullable
    private static BlockHitResult checkHit(ClientPlayerEntity player, BlockPos pos, BlockState state,
                                           ItemStack stack, BlockItem item, BlockPos support, Direction side, Vec3d hit) {
        BlockHitResult result = new BlockHitResult(hit, side, support, false);
        ItemPlacementContext context = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, result);
        if (!context.canPlace()) return null;
        context = item.getPlacementContext(context);
        if (context == null || !context.getBlockPos().equals(pos)) return null;
        BlockState predicted = ((PrinterBlockItem) item).nyaitmatica_placementState(context);
        if (predicted == null || !predicted.isOf(state.getBlock())) return null;
        return doubleSlab(state) || samePlacement(state, predicted) ? result : null;
    }
}

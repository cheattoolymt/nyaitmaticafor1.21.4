package fi.dy.masa.litematica.mixin.block;

import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BlockItem.class)
public interface PrinterBlockItem
{
    // Use the item's own rules, including floor/wall variants, before actually clicking.
    @Invoker("getPlacementState")
    BlockState nyaitmatica_placementState(ItemPlacementContext context);
}

package fi.dy.masa.litematica.printer;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.printer.schematica.SchematicPrinter;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.malilib.util.InfoUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class PrinterController
{
    public static final PrinterController INSTANCE = new PrinterController();

    private final SchematicPrinter printer = SchematicPrinter.INSTANCE;
    private SchematicPlacement target;
    private ClientPlayerEntity sampledPlayer;
    private Vec3d playerPosition;
    private boolean targetChanged;
    private int ticks = -1;

    private PrinterController() {}

    public boolean toggle(MinecraftClient mc)
    {
        if (this.printer.isPrinting())
        {
            this.printer.setPrinting(false);
            InfoUtils.printActionbarMessage("litematica.printer.message.off");
            return true;
        }

        if (!PrinterConfig.ENABLED.getBooleanValue())
        {
            InfoUtils.printActionbarMessage("litematica.printer.message.disabled");
            return true;
        }

        SchematicPlacement placement = DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();
        if (mc.world == null || mc.player == null || placement == null || !placement.isEnabled() ||
                ((this.target != placement || this.targetChanged) && !this.setTarget(placement, mc)))
        {
            InfoUtils.printActionbarMessage("litematica.printer.message.no_placement");
            return true;
        }

        this.sampledPlayer = null;
        this.printer.togglePrinting();
        InfoUtils.printActionbarMessage("litematica.printer.message.on");
        return true;
    }

    public void invalidate(SchematicPlacement placement)
    {
        this.targetChanged |= this.target == placement;
    }

    public void reset()
    {
        this.stop();
        this.printer.resetPendingSupportUpdates();
        this.ticks = -1;
        this.sampledPlayer = null;
        this.playerPosition = null;
        PrinterConfig.resetSwapSlots();
    }

    private void stop()
    {
        this.printer.setSchematic(null);
        this.target = null;
        this.targetChanged = false;
    }

    private boolean setTarget(SchematicPlacement placement, MinecraftClient mc)
    {
        PrinterSchematic schematic = PrinterSchematic.create(placement, mc);
        if (schematic == null)
        {
            this.stop();
            return false;
        }

        this.printer.setSchematic(schematic);
        this.target = placement;
        this.targetChanged = false;
        return true;
    }

    public void onRenderTick(MinecraftClient mc)
    {
        if (this.printer.isPrinting() && mc.player != null)
        {
            this.sampledPlayer = mc.player;
            this.playerPosition = mc.player.getLerpedPos(mc.getRenderTickCounter().getTickDelta(false));
        }
    }

    public void onClientTick(MinecraftClient mc)
    {
        if (this.target == null)
        {
            return;
        }

        if (mc.world == null || mc.player == null || !this.target.isEnabled() ||
                this.target != DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement() ||
                !PrinterConfig.ENABLED.getBooleanValue())
        {
            this.stop();
            return;
        }

        if (!this.printer.isPrinting())
        {
            return;
        }

        if (this.targetChanged)
        {
            if (!this.setTarget(this.target, mc))
            {
                return;
            }
            this.printer.setPrinting(true);
        }

        if (!mc.isPaused() && mc.interactionManager != null && mc.player.currentScreenHandler == mc.player.playerScreenHandler && this.ticks-- < 0)
        {
            this.ticks = PrinterConfig.PLACE_DELAY.getIntegerValue();
            this.printer.print(mc.world, mc.player, this.sampledPlayer == mc.player
                    ? this.playerPosition : mc.player.getPos());
        }
    }
}

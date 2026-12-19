package io.github.cheattoolymt;

import java.io.File;
import java.util.List;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.CommandBlockBlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemStack;
import net.minecraft.world.GameMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.WorldCreator;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.WorldPresets;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.util.PasteNbtBehavior;
import fi.dy.masa.litematica.config.Hotkeys;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.gui.GuiConfigs;
import fi.dy.masa.litematica.printer.PrinterConfig;
import fi.dy.masa.litematica.printer.schematica.SchematicPrinter;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.malilib.hotkeys.KeybindMulti;
import fi.dy.masa.malilib.util.LayerMode;

/** Run only in an isolated game directory with -Dnyaitmatica.smoke=true. */
public final class PrinterSmoke implements ClientModInitializer {
    private static final String COMMAND = "say nyaitmatica-smoke";
    private boolean starting;
    private volatile boolean done;
    private int ticks;
    private volatile BlockPos start;
    private volatile int stage;
    private SchematicPlacement placement;
    private int firstSlot;
    private int waitingSince;
    private static final SchematicPrinter PRINTER = SchematicPrinter.INSTANCE;

    private static void check(boolean success, String label) {
        if (!success) throw new AssertionError(label);
    }

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("nyaitmatica.smoke")) return;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (done || start == null) return;
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var world = server.getOverworld();
            BlockPos survival = start.west(3);
            if (stage == 6) {
                world.setBlockState(start.north(2), Blocks.DIRT.getDefaultState());
                world.setBlockState(start.north(3), Blocks.LIME_WOOL.getDefaultState());
                stage = 7;
            } else if (stage == 8 && world.getBlockState(start.north(2)).isOf(Blocks.BLUE_CONCRETE) &&
                    world.getBlockState(start.north(4)).isOf(Blocks.YELLOW_CONCRETE)) {
                check(world.getBlockState(start.north(3)).isOf(Blocks.LIME_WOOL), "destroyed gap between regions");
                stage = 9;
            } else if (stage == 10) {
                world.setBlockState(start.west(3).north(2), Blocks.COMMAND_BLOCK.getDefaultState());
                stage = 11;
            } else if (stage == 12 || stage == 13) {
                var block = (CommandBlockBlockEntity) world.getBlockEntity(start.west(3).north(2));
                String command = block.getCommandExecutor().getCommand();
                if (stage == 12) check(command.isEmpty(), "command copied without opt-in");
                if (stage == 13 && COMMAND.equals(command)) stage = 14;
            } else if (stage == 14) {
                player.changeGameMode(GameMode.SURVIVAL);
                stage = 15;
            } else if (stage == 17) {
                check(world.getBlockState(survival).isAir(), "printed without materials");
                player.getInventory().setStack(10, new ItemStack(Blocks.OBSIDIAN, 2));
                player.getInventory().setStack(11, new ItemStack(Blocks.STONE_SLAB, 3));
                stage = 18;
            } else if (stage == 18 && world.getBlockState(survival).isOf(Blocks.OBSIDIAN) &&
                    world.getBlockState(survival.east()).isOf(Blocks.STONE_SLAB) &&
                    world.getBlockState(survival.east()).get(SlabBlock.TYPE) == SlabType.DOUBLE) {
                var inventory = player.getInventory();
                check(inventory.getStack(5).isOf(Blocks.OBSIDIAN.asItem()) && inventory.getStack(5).getCount() == 1,
                        "survival inventory swap / consumption");
                check(inventory.getStack(6).isOf(Blocks.STONE_SLAB.asItem()) && inventory.getStack(6).getCount() == 1,
                        "double slab consumption");
                stage = 19;
            } else if (stage == 2 && world.getBlockState(start).isOf(Blocks.COBBLESTONE) &&
                world.getBlockState(start.east()).isOf(Blocks.RED_CONCRETE) &&
                world.getBlockState(start.south()).isOf(Blocks.CYAN_TERRACOTTA) &&
                world.getBlockState(start.up()).isOf(Blocks.SAND) &&
                world.getBlockState(start.up(2)).isOf(Blocks.RED_CONCRETE_POWDER) &&
                world.getBlockState(start.east().up(2)).isAir()) {
                System.out.println("NYA PASS server confirmed supported stack and unsupported sand skipped");
                stage = 3;
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (done) { mc.scheduleStop(); return; }
            try {
                if (!starting && mc.currentScreen instanceof TitleScreen && mc.getOverlay() == null) {
                    starting = true;
                    createWorld(mc);
                } else if (starting && mc.player != null && mc.world != null && mc.currentScreen == null) {
                    run(mc);
                }
            } catch (Throwable error) {
                System.out.println("NYA FAIL");
                error.printStackTrace();
                done = true;
            }
        });
    }

    private static void createWorld(MinecraftClient mc) throws Exception {
        var loader = FabricLoader.getInstance();
        check(loader.isModLoaded("nyaitmatica") && loader.isModLoaded("malilib") &&
                !loader.isModLoaded("litematica"), "unexpected mod IDs");
        CreateWorldScreen.show(mc, mc.currentScreen);
        var screen = (CreateWorldScreen) mc.currentScreen;
        var creator = screen.getWorldCreator();
        creator.setGameMode(WorldCreator.Mode.CREATIVE);
        creator.setCheatsEnabled(true);
        creator.setWorldType(creator.getNormalWorldTypes().stream()
                .filter(t -> t.preset() != null && t.preset().matchesKey(WorldPresets.FLAT)).findFirst().orElseThrow());
        creator.setSeed("123");
        String name = loader.getMappingResolver().mapMethodName("intermediary", "net.minecraft.class_525", "method_2736", "()V");
        var create = CreateWorldScreen.class.getDeclaredMethod(name);
        create.setAccessible(true);
        create.invoke(screen);
    }

    private static void toggle() {
        for (int action : List.of(GLFW.GLFW_PRESS, GLFW.GLFW_RELEASE)) {
            KeybindMulti.onKeyInputPre(GLFW.GLFW_KEY_P, 0, 0, action);
            Hotkeys.TOGGLE_PRINTER.getKeybind().updateIsPressed();
        }
    }

    private void run(MinecraftClient mc) {
        var manager = DataManager.getSchematicPlacementManager();
        var layers = DataManager.getRenderLayerRange();
        ++ticks;
        if (ticks == 10) {
            DataManager.setConfigGuiTab(GuiConfigs.ConfigGuiTab.PRINTER);
            GuiConfigs gui = new GuiConfigs();
            mc.setScreen(gui);
            check(gui.getConfigs().size() == 17, "Printer tab");
            mc.setScreen(null);
            System.out.println("NYA PASS opened Printer settings");
        }
        check(ticks < 320, "timed out at stage " + stage);
        if (ticks == 20) {
            check(mc.player.isCreative(), "expected creative");
            check(PrinterConfig.OPTIONS.size() == 17, "options");
            System.out.println("NYA labels " + GuiConfigs.ConfigGuiTab.PRINTER.getDisplayName() + " / " +
                    Hotkeys.TOGGLE_PRINTER.getConfigGuiDisplayName() + " / " + PrinterConfig.PLACE_DELAY.getConfigGuiDisplayName());
            check(!Hotkeys.TOGGLE_PRINTER.getConfigGuiDisplayName().contains(".") &&
                  !PrinterConfig.PLACE_DELAY.getConfigGuiDisplayName().contains(".") &&
                  !PrinterConfig.PLACE_DELAY.getComment().contains(".comment."), "translations");
            Hotkeys.TOGGLE_PRINTER.getKeybind().setValueFromString("P");
            PrinterConfig.PLACE_DELAY.setIntegerValue(2);
            Configs.saveToFile();
            PrinterConfig.PLACE_DELAY.setIntegerValue(0);
            Configs.loadFromFile();
            check(PrinterConfig.PLACE_DELAY.getIntegerValue() == 2, "config round trip");
            PrinterConfig.PLACE_DELAY.setIntegerValue(1);
            Configs.Visuals.ENABLE_RENDERING.setBooleanValue(false);
            firstSlot = mc.player.getInventory().selectedSlot;
            BlockPos base = mc.player.getBlockPos().add(1, 0, 1);
            check(base.getY() < 0, "negative Y test");
            var area = new AreaSelection();
            area.setName("Printer smoke");
            area.addSubRegionBox(new Box(BlockPos.ORIGIN, new BlockPos(1, 2, 1), "region"), false);
            var schema = LitematicaSchematic.createEmptySchematic(area, "Smoke");
            var blocks = schema.getSubRegionContainer("region");
            blocks.set(0, 0, 0, Blocks.COBBLESTONE.getDefaultState());
            blocks.set(1, 0, 0, Blocks.RED_CONCRETE.getDefaultState());
            blocks.set(0, 0, 1, Blocks.CYAN_TERRACOTTA.getDefaultState());
            blocks.set(0, 1, 0, Blocks.SAND.getDefaultState());
            blocks.set(0, 2, 0, Blocks.RED_CONCRETE_POWDER.getDefaultState());
            blocks.set(1, 2, 0, Blocks.SAND.getDefaultState());
            File file = new File("nyaitmatica-smoke", "test-" + System.nanoTime() + ".litematic");
            check(schema.writeToFile(file.getParentFile(), file.getName(), false), "write schematic");
            schema = LitematicaSchematic.createFromFile(file.getParentFile(), file.getName());
            check(schema != null, "read schematic");
            var temp = manager.createPlacementForFile(schema, file, base, true, false);
            manager.addSchematicPlacement(temp, false);
            temp.setRotation(BlockRotation.CLOCKWISE_90, null);
            temp.setMirror(BlockMirror.FRONT_BACK, null);
            temp.toggleLocked();
            check(manager.findPlacementForFile(file) == temp, "reuse");
            manager.removeSchematicPlacement(temp);
            var json = manager.toJson();
            manager.loadFromJson(json.deepCopy());
            var restored = manager.createPlacementForFile(schema, file, BlockPos.ORIGIN, true, true);
            check(restored.getOrigin().equals(base) && restored.getRotation() == BlockRotation.CLOCKWISE_90 &&
                    restored.getMirror() == BlockMirror.FRONT_BACK && restored.isLocked(), "restore");
            System.out.println("NYA PASS .litematic read/write, placement JSON, restore origin, rotation, mirror and lock");
            placement = SchematicPlacement.createFor(schema, base, "selected", true, true);
            manager.addSchematicPlacement(placement, false);
            manager.setSelectedSchematicPlacement(placement);
            layers.setLayerMode(LayerMode.SINGLE_LAYER, false);
            layers.setLayerSingle(base.getY());
            start = base;
            toggle();
            check(PRINTER.isPrinting(), "key start");
            stage = 1;
        }
        if (ticks == 55) {
            check(mc.world.getBlockState(start).isOf(Blocks.COBBLESTONE), "first material");
            check(mc.world.getBlockState(start.south()).isOf(Blocks.CYAN_TERRACOTTA), "third material");
            check(mc.world.getBlockState(start.up()).isAir(), "layer restriction");
            check(mc.player.getInventory().selectedSlot == firstSlot, "selected slot restored");
            check(mc.player.getInventory().getStack(5).isOf(Blocks.COBBLESTONE.asItem()), "first swap slot");
            check(mc.player.getInventory().getStack(6).isOf(Blocks.RED_CONCRETE.asItem()), "X before Z");
            check(mc.player.getInventory().getStack(7).isOf(Blocks.CYAN_TERRACOTTA.asItem()), "Z after X");
            System.out.println("NYA PASS key, settings, XZY order, slots 6-8, layer restriction, render off");
            layers.setLayerMode(LayerMode.ALL, false);
            stage = 2;
        } else if (stage == 3 && ticks > 85) {
            toggle();
            check(!PRINTER.isPrinting(), "key stop");
            toggle();
            check(PRINTER.isPrinting(), "key restart");
            placement.setEnabled(false);
            stage = 4;
        } else if (stage == 4) {
            check(!PRINTER.isPrinting(), "disabled placement");
            placement.setEnabled(true);
            toggle();
            check(PRINTER.isPrinting(), "restart after enable");
            manager.setSelectedSchematicPlacement(null);
            stage = 5;
        } else if (stage == 5) {
            check(!PRINTER.isPrinting(), "deselection");
            System.out.println("NYA PASS stop on disable and deselection");
            stage = 6;
        } else if (stage == 7 && mc.world.getBlockState(start.north(2)).isOf(Blocks.DIRT)) {
            var area = new AreaSelection();
            area.setName("Separated regions");
            area.setExplicitOrigin(BlockPos.ORIGIN);
            area.addSubRegionBox(new Box(BlockPos.ORIGIN, BlockPos.ORIGIN, "first"), false);
            area.addSubRegionBox(new Box(BlockPos.ORIGIN.east(2), BlockPos.ORIGIN.east(2), "second"), false);
            var schema = LitematicaSchematic.createEmptySchematic(area, "Smoke");
            schema.getSubRegionContainer("first").set(0, 0, 0, Blocks.BLUE_CONCRETE.getDefaultState());
            schema.getSubRegionContainer("second").set(0, 0, 0, Blocks.YELLOW_CONCRETE.getDefaultState());
            placement = SchematicPlacement.createFor(schema, start.north(2), "transformed", true, true);
            manager.addSchematicPlacement(placement, false);
            placement.setMirror(BlockMirror.FRONT_BACK, null);
            placement.setRotation(BlockRotation.CLOCKWISE_90, null);
            manager.setSelectedSchematicPlacement(placement);
            PrinterConfig.DESTROY_BLOCKS.setBooleanValue(true);
            PrinterConfig.PLACE_INSTANTLY.setBooleanValue(true);
            toggle();
            check(PRINTER.isPrinting(), "transformed start");
            stage = 8;
        } else if (stage == 9) {
            toggle();
            PrinterConfig.DESTROY_BLOCKS.setBooleanValue(false);
            PrinterConfig.PLACE_INSTANTLY.setBooleanValue(false);
            System.out.println("NYA PASS rotation, mirror, creative replacement and protected gap between regions");
            stage = 10;
        } else if (stage == 11 && mc.world.getBlockState(start.west(3).north(2)).isOf(Blocks.COMMAND_BLOCK)) {
            var area = new AreaSelection();
            area.setName("Command");
            area.addSubRegionBox(new Box(BlockPos.ORIGIN, BlockPos.ORIGIN, "test"), false);
            var schema = LitematicaSchematic.createEmptySchematic(area, "Smoke");
            schema.getSubRegionContainer("test").set(0, 0, 0, Blocks.COMMAND_BLOCK.getDefaultState());
            NbtCompound data = new NbtCompound();
            data.putString("Command", COMMAND);
            schema.getBlockEntityMapForRegion("test").put(BlockPos.ORIGIN, data);
            placement = SchematicPlacement.createFor(schema, start.west(3).north(2), "command", true, true);
            manager.addSchematicPlacement(placement, false);
            manager.setSelectedSchematicPlacement(placement);
            Configs.Generic.PASTE_NBT_BEHAVIOR.setOptionListValue(PasteNbtBehavior.NONE);
            toggle();
            check(PRINTER.isPrinting(), "command start");
            waitingSince = ticks;
            stage = 12;
        } else if (stage == 12 && ticks - waitingSince > 16) {
            Configs.Generic.PASTE_NBT_BEHAVIOR.setOptionListValue(PasteNbtBehavior.PLACE_MODIFY);
            stage = 13;
        } else if (stage == 15 && !mc.player.isCreative()) {
            toggle();
            Configs.Generic.PASTE_NBT_BEHAVIOR.setOptionListValue(PasteNbtBehavior.NONE);
            System.out.println("NYA PASS command text only after NBT opt-in");
            PrinterConfig.resetSwapSlots();
            var area = new AreaSelection();
            area.setName("Survival");
            area.addSubRegionBox(new Box(BlockPos.ORIGIN, BlockPos.ORIGIN.east(), "floor"), false);
            var schema = LitematicaSchematic.createEmptySchematic(area, "Smoke");
            var blocks = schema.getSubRegionContainer("floor");
            blocks.set(0, 0, 0, Blocks.OBSIDIAN.getDefaultState());
            blocks.set(1, 0, 0, Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.DOUBLE));
            placement = SchematicPlacement.createFor(schema, start.west(3), "survival", true, true);
            manager.addSchematicPlacement(placement, false);
            manager.setSelectedSchematicPlacement(placement);
            toggle();
            check(PRINTER.isPrinting(), "survival start");
            waitingSince = ticks;
            stage = 16;
        } else if (stage == 16 && ticks - waitingSince > 16) {
            check(mc.world.getBlockState(start.west(3)).isAir(), "missing materials");
            stage = 17;
        } else if (stage == 19) {
            check(mc.player.getInventory().selectedSlot == firstSlot, "survival selected slot restored");
            toggle();
            System.out.println("NYA PASS survival waits for materials, swaps, consumes one block and two slabs");
            System.out.println("NYA ALL PASS");
            done = true;
        }
    }
}

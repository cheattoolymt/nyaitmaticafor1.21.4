package fi.dy.masa.litematica.printer;

import java.util.ArrayDeque;
import java.util.Queue;
import com.google.common.collect.ImmutableList;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.IConfigBase;

public final class PrinterConfig
{
    private static final String PREFIX = "litematica.printer.config.";

    public static final ConfigBoolean ENABLED = option("printerEnabled", true);
    public static final ConfigInteger PLACE_DELAY = integer("placeDelay", 1, 0, 20);
    public static final ConfigInteger TIMEOUT = integer("timeout", 10, 0, 100);
    public static final ConfigInteger PLACE_DISTANCE = integer("placeDistance", 5, 1, 5);
    public static final ConfigBoolean PLACE_INSTANTLY = option("placeInstantly", false);
    public static final ConfigBoolean PLACE_ADJACENT = option("placeAdjacent", true);
    public static final ConfigBoolean DESTROY_BLOCKS = option("destroyBlocks", false);
    public static final ConfigBoolean DESTROY_INSTANTLY = option("destroyInstantly", false);
    private static final ConfigBoolean[] SWAP_SLOTS = new ConfigBoolean[9];
    public static final Queue<Integer> SWAP_SLOTS_QUEUE = new ArrayDeque<>();
    public static final ImmutableList<IConfigBase> OPTIONS;

    static
    {
        ImmutableList.Builder<IConfigBase> builder = ImmutableList.builder();
        builder.add(ENABLED, PLACE_DELAY, TIMEOUT, PLACE_DISTANCE, PLACE_INSTANTLY, PLACE_ADJACENT,
                DESTROY_BLOCKS, DESTROY_INSTANTLY);
        for (int slot = 0; slot < SWAP_SLOTS.length; slot++)
        {
            String name = "swapSlot" + (slot + 1);
            ConfigBoolean option = option(name, slot >= 5, "swapSlot");
            option.setValueChangeCallback(config -> resetSwapSlots());
            SWAP_SLOTS[slot] = option;
            builder.add(option);
        }
        OPTIONS = builder.build();
        resetSwapSlots();
    }

    private PrinterConfig() {}

    public static void resetSwapSlots()
    {
        SWAP_SLOTS_QUEUE.clear();
        for (int slot = 0; slot < SWAP_SLOTS.length; slot++)
        {
            if (SWAP_SLOTS[slot].getBooleanValue())
            {
                SWAP_SLOTS_QUEUE.offer(slot);
            }
        }
    }

    private static ConfigBoolean option(String name, boolean value)
    {
        return option(name, value, name);
    }

    private static ConfigBoolean option(String name, boolean value, String commentKey)
    {
        return new ConfigBoolean(name, value, PREFIX + "comment." + commentKey, PREFIX + "name." + name, PREFIX + "name." + name);
    }

    private static ConfigInteger integer(String name, int value, int min, int max)
    {
        return new ConfigInteger(name, value, min, max, PREFIX + "comment." + name, PREFIX + "name." + name, PREFIX + "name." + name);
    }
}

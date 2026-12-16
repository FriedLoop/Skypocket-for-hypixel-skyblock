package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.render.font.HudText;
import dev.skypocket.skyblock.ItemPickupTracker;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * Recent inventory gains and losses, rendered as {@code +/- count [icon] name} rows.
 *
 * <p>Each row has three columns: the signed count at the origin, the item's icon, then its name. The
 * count column is measured rather than fixed, so a row's icon follows its own count - digits are
 * already tabular (see {@code AtlasText.digitSlot}), so the columns differ only by the sign glyph.
 *
 * <p>The row pitch is not the text line height: a vanilla item icon is 16 units tall and the text
 * pitch at the stock size is 11, so icons would collide between rows. See {@link #rowPitch}.
 */
public final class ItemPickupLogHudElement {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "item_pickup_log");
    /** Gap between the count and the icon, and between the icon and the name. */
    public static final int TEXT_GAP = 4;
    /** Extra space between two row boxes, on top of whichever of text/icon is taller. */
    public static final int LINE_GAP = 2;
    /** Vanilla item icons are drawn at 16x16 GUI units; the pose supplies any extra scale. */
    public static final int ICON_SIZE = 16;

    private ItemPickupLogHudElement() {
    }

    public static void register() {
        HudElementRegistry.addLast(ID, ItemPickupLogHudElement::render);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        ModConfig cfg = ConfigManager.get();
        HudPositionSync.sync(Minecraft.getInstance(), cfg);
        if (!cfg.itemPickupLogBlock.pickupLogEnabled) {
            return;
        }
        List<ItemPickupTracker.Entry> entries = ItemPickupTracker.entries();
        if (entries.isEmpty()) {
            return;
        }
        float scale = cfg.itemPickupLogBlock.pickupLogScale;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cfg.itemPickupLogBlock.pickupLogX, cfg.itemPickupLogBlock.pickupLogY);
        pose.scale(scale, scale);
        int pitch = rowPitch(cfg);
        // The icon is taller than the text, so a row's text is centred on the icon rather than the
        // other way round: the icon starts at the row origin and the text is pushed down to line up
        // with its middle. Same helper as the other icon+text rows, so all of them share a baseline.
        int textY = HudText.iconTextY(ICON_SIZE);
        int y = 0;
        for (ItemPickupTracker.Entry entry : entries) {
            // One string, not two columns: the atlas font now pins `+` and `-` to the same advance
            // as the digits (AtlasText.digitSlot), so a gain row and a loss row measure the same
            // width and the icon below lines up without the element having to work around it.
            String count = count(entry.amount);
            HudText.draw(graphics, cfg, count, 0, y + textY, countColor(entry.amount), true, scale);
            int iconX = HudText.width(cfg, count, scale) + TEXT_GAP;
            graphics.item(iconOf(entry), iconX, y);
            HudText.draw(graphics, cfg, entry.name, iconX + ICON_SIZE + TEXT_GAP, y + textY,
                    entry.rarityColor, true, scale);
            y += pitch;
        }
        pose.popMatrix();
    }

    /**
     * Vertical distance between two rows: the taller of the text pitch and the icon.
     *
     * <p>A 16-unit icon cannot be stepped at the stock 11-unit text pitch - consecutive icons would
     * overlap by five units and read as one smeared column. The pitch therefore grows to fit the
     * icon, and the HUD editor measures the same number (see its bounds path) so the selection frame
     * keeps matching what is drawn.
     */
    public static int rowPitch(ModConfig cfg) {
        return Math.max(HudText.lineHeight(cfg), ICON_SIZE) + LINE_GAP;
    }

    /** Height of the whole log for {@code rows} entries, in local GUI units. */
    public static int height(ModConfig cfg, int rows) {
        if (rows <= 0) {
            return 0;
        }
        return rowPitch(cfg) * rows - LINE_GAP;
    }

    /**
     * Measures a row of the log for the position editor's selection frame.
     *
     * <p>Uses the stand-in {@link #PREVIEW_ROWS}, not the live entries: the frame has to stay the
     * same size while entries come and go, or it would resize under the cursor during a drag. The
     * preview rows are the widest shape the log takes, which is what the frame should enclose.
     *
     * <p>Width is measured column by column - count, gap, icon, gap, name - because that is how the
     * live row is laid out. Summing the parts and then scaling would round differently from the draw
     * path at some scales.
     */
    public static void measure(ModConfig cfg, int originX, int originY, float scale, int[] out) {
        int width = 0;
        for (PreviewRow row : PREVIEW_ROWS) {
            int rowWidth = (int) Math.ceil(HudText.width(cfg, row.count(), scale) * scale)
                    + Math.round(TEXT_GAP * scale)
                    + Math.round(ICON_SIZE * scale)
                    + Math.round(TEXT_GAP * scale)
                    + (int) Math.ceil(HudText.width(cfg, row.name(), scale) * scale);
            width = Math.max(width, rowWidth);
        }
        out[0] = originX;
        out[1] = originY;
        out[2] = width;
        out[3] = Math.round(height(cfg, PREVIEW_ROWS.size()) * scale);
    }

    /**
     * The entry's icon.
     *
     * <p>The row still counts when its stack is gone - {@code clear()} empties the log on a world
     * change, but an entry can outlive the exact stack that produced it - so a barrier stands in
     * rather than the row silently losing its middle column.
     */
    private static ItemStack iconOf(ItemPickupTracker.Entry entry) {
        ItemStack stack = entry.stack;
        return stack == null || stack.isEmpty() ? new ItemStack(Items.BARRIER) : stack;
    }

    public static List<String> previewLines() {
        return List.of("+ 1x Enchanted Diamond", "- 2x Rough Diamond");
    }

    /**
     * Draws both stand-in rows at the current pose origin, for the HUD position editor.
     *
     * <p>The editor's generic path draws one text line per entry and cannot show the icon column or
     * the real row pitch, so the frame it measured disagreed with what the HUD draws. This is the
     * same layout the live element uses, with stand-in data.
     */
    public static void preview(GuiGraphicsExtractor graphics, ModConfig cfg) {
        float scale = cfg.itemPickupLogBlock.pickupLogScale;
        int pitch = rowPitch(cfg);
        int textY = HudText.iconTextY(ICON_SIZE);
        int y = 0;
        for (PreviewRow row : PREVIEW_ROWS) {
            HudText.draw(graphics, cfg, row.count(), 0, y + textY, row.color(), true, scale);
            int iconX = HudText.width(cfg, row.count(), scale) + TEXT_GAP;
            graphics.item(new ItemStack(row.icon()), iconX, y);
            HudText.draw(graphics, cfg, row.name(), iconX + ICON_SIZE + TEXT_GAP, y + textY,
                    row.color(), true, scale);
            y += pitch;
        }
    }

    /** The rows the position editor measures. */
    public static List<PreviewRow> previewRows() {
        return PREVIEW_ROWS;
    }

    /** One measured row: the count column, the name and the icon to draw between them. */
    public record PreviewRow(String count, String name, Item icon) {
        /** Row colour: the count is green for a gain, red for a loss. */
        public int color() {
            return count.startsWith("-") ? 0xFFFF5555 : 0xFF55FF55;
        }
    }

    private static final List<PreviewRow> PREVIEW_ROWS = List.of(
            new PreviewRow("+ 1x", "Enchanted Diamond", Items.DIAMOND),
            new PreviewRow("- 2x", "Rough Diamond", Items.DIAMOND));

    private static String count(int amount) {
        return (amount > 0 ? "+ " : "- ") + Math.abs(amount) + "x";
    }

    private static int countColor(int amount) {
        return amount > 0 ? 0xFF55FF55 : 0xFFFF5555;
    }
}

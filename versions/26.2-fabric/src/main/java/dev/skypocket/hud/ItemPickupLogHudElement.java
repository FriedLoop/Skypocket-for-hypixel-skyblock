package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.render.HudText;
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
        // The sign gets its own fixed-width column (see signColumnWidth); the count follows it.
        int signWidth = signColumnWidth(cfg, scale);
        int y = 0;
        for (ItemPickupTracker.Entry entry : entries) {
            int color = countColor(entry.amount);
            HudText.draw(graphics, cfg, countSign(entry.amount), 0, y + textY, color, true, scale);
            HudText.draw(graphics, cfg, countMagnitude(entry.amount), signWidth, y + textY,
                    color, true, scale);
            int iconX = signWidth + HudText.width(cfg, countMagnitude(entry.amount), scale) + TEXT_GAP;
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
     * <p>The editor's generic path draws one text line per entry, which cannot show the icon column
     * or the real row pitch - so the frame it measured disagreed with what the HUD draws. This is the
     * same layout the live element uses, with stand-in data.
     */
    public static void preview(GuiGraphicsExtractor graphics, ModConfig cfg) {
        float scale = cfg.itemPickupLogBlock.pickupLogScale;
        int pitch = rowPitch(cfg);
        int textY = HudText.iconTextY(ICON_SIZE);
        int signWidth = signColumnWidth(cfg, scale);
        int y = 0;
        for (PreviewRow row : PREVIEW_ROWS) {
            HudText.draw(graphics, cfg, row.sign(), 0, y + textY, row.color(), true, scale);
            HudText.draw(graphics, cfg, row.magnitude(), signWidth, y + textY, row.color(), true,
                    scale);
            int iconX = signWidth + HudText.width(cfg, row.magnitude(), scale) + TEXT_GAP;
            graphics.item(new ItemStack(row.icon()), iconX, y);
            HudText.draw(graphics, cfg, row.name, iconX + ICON_SIZE + TEXT_GAP, y + textY,
                    row.color(), true, scale);
            y += pitch;
        }
    }

    /**
     * The rows the position editor measures, as {@code sign}, {@code magnitude} and {@code name}.
     *
     * <p>The editor cannot split the drawn row itself any more: the sign is a separate column whose
     * width comes from the font, so measuring the row as one string would under-count by the sign's
     * advance (2 units in the atlas font). It asks for the three parts instead.
     */
    public static List<PreviewRow> previewRows() {
        return PREVIEW_ROWS;
    }

    /** One measured row: the two count columns and the name. */
    public record PreviewRow(String sign, String magnitude, String name, Item icon) {
        /** Column colour: the count is green for a gain, red for a loss. */
        public int color() {
            return "-".equals(sign) ? 0xFFFF5555 : 0xFF55FF55;
        }
    }

    private static final List<PreviewRow> PREVIEW_ROWS = List.of(
            new PreviewRow("+", "1x", "Enchanted Diamond", Items.DIAMOND),
            new PreviewRow("-", "2x", "Rough Diamond", Items.DIAMOND));

    private static String count(int amount) {
        return countSign(amount) + " " + Math.abs(amount) + "x";
    }

    /** {@code "+"} or {@code "-"}, drawn as its own fixed-width column. */
    private static String countSign(int amount) {
        return amount > 0 ? "+" : "-";
    }

    /** {@code "3x"} / {@code "12x"}, drawn after the sign column. */
    private static String countMagnitude(int amount) {
        return Math.abs(amount) + "x";
    }

    /**
     * Width of the sign column, in local GUI units.
     *
     * <p>The two signs are <b>not</b> the same width in the atlas font: {@code +} is 6.00 GUI units
     * and {@code -} is 4.00, because {@code AtlasText.digitSlot} pins only {@code 0-9} to a shared
     * advance. Drawn as one string, that makes a gain row's icon and name sit 2 units right of a loss
     * row's. The vanilla font has no such problem (every printable ASCII glyph there advances 6), but
     * the column has to be measured the same way in both, so it is measured from the widest sign of
     * whichever font is active.
     */
    public static int signColumnWidth(ModConfig cfg, float scale) {
        return Math.max(HudText.width(cfg, "+", scale), HudText.width(cfg, "-", scale));
    }

    private static int countColor(int amount) {
        return amount > 0 ? 0xFF55FF55 : 0xFFFF5555;
    }
}

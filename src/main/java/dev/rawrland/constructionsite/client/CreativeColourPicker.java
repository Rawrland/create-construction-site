package dev.rawrland.constructionsite.client;

import dev.rawrland.constructionsite.CreateConstructionSite;
import dev.rawrland.constructionsite.registry.ModItems;
import dev.rawrland.constructionsite.registry.PaintedItems;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

/**
 * The creative colour picker (add-creative-colour-picker, owner, 5 December 2026): the creative tab
 * shows only the bare tools and plating; clicking one (right click, or the button set in the client
 * config) pops up a palette right over it with every
 * version (bare and the 16 colours). Clicking a version puts it on the cursor, as taking it from the
 * tab does (with Shift or a middle click, a full stack). The palette closes as soon as the mouse leaves it; Esc closes
 * the whole inventory as usual. Shift-click on the tab slot still takes the bare one directly. The
 * coloured versions stay findable through the creative search.
 */
public final class CreativeColourPicker {

    private static final int COLUMNS = 6;
    private static final int CELL = 20;
    /**
     * The frame: black and yellow hazard stripes, like a warning sign on a site (owner, 5 December
     * 2026: "try it out once"). False draws the brass frame instead.
     */
    private static final boolean HAZARD = true;
    private static final int BAND = 4;
    private static final int PAD = HAZARD ? BAND + 5 : 5;
    private static final int HEADER = 14;
    /** How far the mouse may stray past the edge before it closes, and how long it may (ms). */
    private static final int MARGIN = 3;
    private static final long OPEN_MS = 90;

    // Create-like colours: dark steel panel with a brass frame.
    private static final int SHADOW = 0x90000000;
    private static final int FRAME_DARK = 0xFF4A3410;
    private static final int FRAME = 0xFFB8862E;
    private static final int FRAME_LIGHT = 0xFFF0C860;
    private static final int PANEL = 0xF0262321;
    private static final int CELL_DARK = 0xFF141312;
    private static final int CELL_FILL = 0xFF34302C;
    private static final int CELL_LIGHT = 0xFF4E4842;
    private static final int TITLE = 0xFFF5D98C;
    private static final int HAZARD_YELLOW = 0xFFF2C21B;
    private static final int HAZARD_BLACK = 0xFF161616;

    @Nullable
    private static Palette open;
    /**
     * The mouse button whose release is swallowed, or -1. A release over a creative slot with an
     * item on the cursor counts as a click on that slot, and a click on a creative slot deletes what
     * the cursor holds: the picked colour vanished (owner, 6 December 2026: "like plop").
     */
    private static int swallowRelease = -1;
    /** The colour under the mouse in the open palette, or null. */
    @Nullable
    private static ItemStack hoveredVersion;
    /** Set while the palette draws its own tooltip, so that one is not hidden. */
    private static boolean ownTooltip;

    private record Palette(Screen screen, List<ItemStack> versions, int x, int y, long openedAt) {
        int rows() {
            return (versions.size() + COLUMNS - 1) / COLUMNS;
        }

        int width() {
            return COLUMNS * CELL + 2 * PAD;
        }

        int height() {
            return HEADER + rows() * CELL + 2 * PAD;
        }

        boolean inside(double mx, double my, int margin) {
            return mx >= x - margin && my >= y - margin && mx < x + width() + margin && my < y + height() + margin;
        }

        int cellX(int index) {
            return x + PAD + index % COLUMNS * CELL;
        }

        int cellY(int index) {
            return y + PAD + HEADER + index / COLUMNS * CELL;
        }

        /** The version under the mouse, or -1. */
        int at(double mx, double my) {
            for (int i = 0; i < versions.size(); i++) {
                if (mx >= cellX(i) && my >= cellY(i) && mx < cellX(i) + CELL && my < cellY(i) + CELL) {
                    return i;
                }
            }
            return -1;
        }
    }

    private CreativeColourPicker() {
    }

    /** Every painted item list of the mod, for finding the versions of an item. */
    private static List<PaintedItems<?>> groups() {
        return List.of(ModItems.EXCAVATOR_BUCKETS, ModItems.BULLDOZER_BLADES, ModItems.DUMP_BODIES,
            ModItems.DOUBLE_TELESCOPIC_BOOMS, ModItems.TRIPLE_TELESCOPIC_BOOMS, ModItems.HYDRAULIC_CYLINDERS,
            ModItems.OPERATOR_CONSOLES, ModItems.CRANE_HOOKS, ModItems.AUTO_HOOKS, ModItems.BRASS_PLATING,
            ModItems.BRASS_PLATING_STAIRS, ModItems.BRASS_PLATING_SLABS, ModItems.CORRUGATED_SHEETS);
    }

    /** All versions of the item (bare first, then the colours), or null if it has none. */
    @Nullable
    private static List<ItemStack> versionsOf(Item item) {
        for (PaintedItems<?> group : groups()) {
            for (var version : group.all()) {
                if (version.get() == item) {
                    List<ItemStack> stacks = new ArrayList<>();
                    for (var each : group.pickerOrder()) {
                        stacks.add(new ItemStack(each.get()));
                    }
                    return stacks;
                }
            }
        }
        return null;
    }

    /** The hovered slot, if it is a creative tab slot (not the inventory or hotbar) with a painted item. */
    @Nullable
    private static Slot pickableSlot(CreativeModeInventoryScreen screen) {
        if (screen.isInventoryOpen()) {
            return null;
        }
        Slot slot = screen.getSlotUnderMouse();
        if (slot == null || slot.container instanceof Inventory || !slot.hasItem()
            || versionsOf(slot.getItem().getItem()) == null) {
            return null;
        }
        return slot;
    }

    public static void onMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        double mx = event.getMouseX();
        double my = event.getMouseY();
        if (open != null && open.screen() == screen) {
            int index = open.at(mx, my);
            boolean left = event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT;
            boolean middle = event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            if (!open.inside(mx, my, MARGIN)) {
                open = null;
                swallowRelease = event.getButton();
                event.setCanceled(true);
                return;
            }
            if (index >= 0 && (left || middle)) {
                ItemStack stack = open.versions().get(index).copy();
                // Shift-click or middle click: a full stack, like middle-clicking in the creative tab
                // (owner, 6 December 2026).
                if (Screen.hasShiftDown() || middle) {
                    stack.setCount(stack.getMaxStackSize());
                }
                screen.getMenu().setCarried(stack);
                open = null;
                swallowRelease = event.getButton();
                event.setCanceled(true);
                return;
            }
            // Any other button on the palette is left to other mods first (onMouseClickLate).
            return;
        }
        open = null;
        // The configured button opens it (right by default); Shift-click and other buttons work as usual.
        if (event.getButton() != ClientConfig.COLOUR_PICKER_BUTTON.get().glfw || Screen.hasShiftDown()
            || !screen.getMenu().getCarried().isEmpty()) {
            return;
        }
        Slot slot = pickableSlot(screen);
        if (slot == null) {
            return;
        }
        List<ItemStack> versions = versionsOf(slot.getItem().getItem());
        // The bare version's cell lies right over the clicked slot, so the mouse starts inside;
        // the palette opens upwards over it.
        int slotX = screen.getGuiLeft() + slot.x;
        int slotY = screen.getGuiTop() + slot.y;
        Palette size = new Palette(screen, versions, 0, 0, 0);
        int x = slotX - 2 - PAD;
        int y = slotY - 2 - PAD - HEADER;
        // Kept within the creative window's width, so it does not reach over item lists beside it
        // (JEI, EMI; owner, 6 December 2026). The clicked slot stays under the palette either way.
        x = Math.min(x, screen.getGuiLeft() + screen.getXSize() - size.width());
        x = Math.max(2, Math.min(x, screen.width - size.width() - 2));
        y = Math.max(2, Math.min(y, screen.height - size.height() - 2));
        open = new Palette(screen, versions, x, y, System.currentTimeMillis());
        swallowRelease = event.getButton();
        event.setCanceled(true);
    }

    /**
     * Last in line: whatever button other mods did not take on the open palette, the screen behind
     * does not get either (it would act on the slot under the palette).
     */
    public static void onMouseClickLate(ScreenEvent.MouseButtonPressed.Pre event) {
        if (open != null && open.screen() == event.getScreen()) {
            swallowRelease = event.getButton();
            event.setCanceled(true);
        }
    }

    /**
     * Keys over the palette: other mods (JEI's R and U, bookmarks, Ponder's W) have had them first
     * and see the colour under the mouse as the hovered slot. Here, last in line: the hotbar keys put
     * a full stack of that colour into the hotbar slot, as they do over a creative tab item; the
     * other keys that act on the hovered slot (drop, swap to offhand, pick) are kept from the slot
     * behind the palette.
     */
    public static void onKeyLate(ScreenEvent.KeyPressed.Pre event) {
        Palette palette = open;
        if (palette == null || palette.screen() != event.getScreen()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        var options = minecraft.options;
        int key = event.getKeyCode();
        int scan = event.getScanCode();
        for (int i = 0; i < options.keyHotbarSlots.length; i++) {
            if (options.keyHotbarSlots[i].matches(key, scan)) {
                if (hoveredVersion != null && minecraft.player != null && minecraft.gameMode != null) {
                    ItemStack stack = hoveredVersion.copyWithCount(hoveredVersion.getMaxStackSize());
                    minecraft.player.getInventory().setItem(i, stack);
                    minecraft.gameMode.handleCreativeModeItemAdd(stack, 36 + i);
                }
                event.setCanceled(true);
                return;
            }
        }
        if (options.keyDrop.matches(key, scan) || options.keySwapOffhand.matches(key, scan)
            || options.keyPickItem.matches(key, scan)) {
            event.setCanceled(true);
        }
    }

    public static void onMouseRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getButton() == swallowRelease) {
            swallowRelease = -1;
            event.setCanceled(true);
        }
    }

    /** Whether the palette is open on this screen (ContainerTooltipMixin). */
    public static boolean isOpenOn(Object screen) {
        return open != null && open.screen() == screen;
    }

    public static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (open != null && open.screen() == event.getScreen()) {
            event.setCanceled(true);
        }
    }

    public static void onClose(ScreenEvent.Closing event) {
        open = null;
        hoveredVersion = null;
        swallowRelease = -1;
    }

    /** The slot under the palette shows no tooltip of its own. */
    public static void onTooltipRender(RenderTooltipEvent.Pre event) {
        if (open != null && !ownTooltip) {
            event.setCanceled(true);
        }
    }

    public static void onRender(ScreenEvent.Render.Post event) {
        Palette palette = open;
        if (palette == null) {
            return;
        }
        int mx = event.getMouseX();
        int my = event.getMouseY();
        boolean young = System.currentTimeMillis() - palette.openedAt() < OPEN_MS;
        if (palette.screen() != event.getScreen()
            || palette.screen() instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen()
            || !young && !palette.inside(mx, my, MARGIN)) {
            open = null;
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int x = palette.x();
        int y = palette.y();
        int w = palette.width();
        int h = palette.height();

        // A short pop: grows from 85 % to full size around the clicked slot.
        float grow = Math.min(1F, (System.currentTimeMillis() - palette.openedAt()) / (float) OPEN_MS);
        float scale = 0.85F + 0.15F * (1 - (1 - grow) * (1 - grow));
        float originX = palette.cellX(0) + CELL / 2F;
        float originY = palette.cellY(0) + CELL / 2F;

        // Everything behind it is dimmed, the inventory and item lists beside it alike, so the
        // palette has the focus (owner, 6 December 2026).
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 900);
        int fade = (int) (0x70 * grow);
        graphics.fill(0, 0, palette.screen().width, palette.screen().height, fade << 24);
        graphics.pose().popPose();

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 950);
        graphics.pose().translate(originX, originY, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.pose().translate(-originX, -originY, 0);

        graphics.fill(x + 2, y + 2, x + w + 2, y + h + 2, SHADOW);
        if (HAZARD) {
            // A black rim, a band of diagonal black and yellow stripes all round, a black rim, the panel.
            graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, HAZARD_BLACK);
            stripes(graphics, x, y, x + w, y + BAND);
            stripes(graphics, x, y + h - BAND, x + w, y + h);
            stripes(graphics, x, y + BAND, x + BAND, y + h - BAND);
            stripes(graphics, x + w - BAND, y + BAND, x + w, y + h - BAND);
            graphics.fill(x + BAND, y + BAND, x + w - BAND, y + h - BAND, HAZARD_BLACK);
            graphics.fill(x + BAND + 1, y + BAND + 1, x + w - BAND - 1, y + h - BAND - 1, PANEL);
        } else {
            // Brass frame (dark rim, brass, highlight on top and left), panel.
            graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, FRAME_DARK);
            graphics.fill(x, y, x + w, y + h, FRAME);
            graphics.fill(x, y, x + w, y + 1, FRAME_LIGHT);
            graphics.fill(x, y, x + 1, y + h, FRAME_LIGHT);
            graphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
        }

        // Title: the bare item's name, and a thin line under it.
        Component title = palette.versions().get(0).getHoverName();
        graphics.drawString(font, title, x + PAD, y + PAD + 1, HAZARD ? HAZARD_YELLOW : TITLE, true);
        graphics.fill(x + PAD, y + PAD + HEADER - 3, x + w - PAD, y + PAD + HEADER - 2, HAZARD ? 0xFF5A4A10 : FRAME_DARK);

        int hovered = palette.at(mx, my);
        // The hovered slot, for other mods and Ponder: the colour under the mouse, or nothing over
        // the rest of the palette (never the slot behind it). Set after the screen drew itself, so
        // it holds until the next frame, when key presses and clicks come in.
        hoveredVersion = hovered >= 0 && !young ? palette.versions().get(hovered) : null;
        if (palette.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container) {
            Slot fake = null;
            if (hoveredVersion != null) {
                SimpleContainer holder = new SimpleContainer(1);
                holder.setItem(0, hoveredVersion.copy());
                fake = new Slot(holder, 0, palette.cellX(hovered) + 2 - container.getGuiLeft(),
                    palette.cellY(hovered) + 2 - container.getGuiTop());
            }
            ((dev.rawrland.constructionsite.mixin.ContainerScreenAccessor) container).create_construction_site$setHoveredSlot(fake);
        }
        for (int i = 0; i < palette.versions().size(); i++) {
            int cx = palette.cellX(i);
            int cy = palette.cellY(i);
            // A sunk slot: dark top-left, light bottom-right.
            graphics.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, CELL_LIGHT);
            graphics.fill(cx + 1, cy + 1, cx + CELL - 2, cy + CELL - 2, CELL_DARK);
            graphics.fill(cx + 2, cy + 2, cx + CELL - 2, cy + CELL - 2, CELL_FILL);
            if (i == hovered) {
                graphics.fill(cx, cy, cx + CELL, cy + CELL, HAZARD ? HAZARD_YELLOW : FRAME_LIGHT);
                graphics.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0xFF6A5528);
            }
            graphics.renderItem(palette.versions().get(i), cx + 2, cy + 2);
        }
        graphics.pose().popPose();

        if (hovered >= 0 && !young) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 950);
            ownTooltip = true;
            try {
                graphics.renderTooltip(font, palette.versions().get(hovered), mx, my);
            } finally {
                ownTooltip = false;
            }
            graphics.pose().popPose();
        }
    }

    /**
     * Fills a rectangle with diagonal hazard stripes, 4 pixels wide, row by row. The stripes are
     * placed by screen position, so the bands round the panel join up.
     */
    private static void stripes(GuiGraphics graphics, int x0, int y0, int x1, int y1) {
        final int width = 4;
        for (int y = y0; y < y1; y++) {
            int x = x0;
            while (x < x1) {
                int phase = Math.floorMod(x + y, 2 * width);
                boolean yellow = phase < width;
                int run = Math.min(x1 - x, (yellow ? width : 2 * width) - phase);
                graphics.fill(x, y, x + run, y + 1, yellow ? HAZARD_YELLOW : HAZARD_BLACK);
                x += run;
            }
        }
    }

    /**
     * A small mark in the top right corner of every item in a creative tab that has the
     * colour picker, so it shows at a glance which ones come in colours (owner, 6 December 2026).
     * Drawn with the slots, before the tooltip, so tooltips still cover it.
     */
    public static void onForeground(net.neoforged.neoforge.client.event.ContainerScreenEvent.Render.Foreground event) {
        if (!(event.getContainerScreen() instanceof CreativeModeInventoryScreen screen) || screen.isInventoryOpen()) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        graphics.pose().pushPose();
        // Slots draw their items 100 up, an item itself 150 more, and a block item reaches about 16
        // past that; the stack count sits at 300. Above all of it, below tooltips (400) (owner,
        // 6 December 2026: the plus was behind block items).
        graphics.pose().translate(0, 0, 350);
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory || !slot.hasItem() || !slot.isActive()
                || versionsOf(slot.getItem().getItem()) == null) {
                continue;
            }
            swatch(graphics, slot.x, slot.y);
        }
        graphics.pose().popPose();
    }

    /**
     * The mark in the item's top right corner (owner, 6 December 2026: "top right", and not the four
     * squares, "this looks like a microsoft logo"). BRUSH: a paint brush with a red tip (owner: "i
     * was thinking about a brush"); PALETTE: a little painter's palette; RAINBOW: a corner of
     * rainbow stripes.
     */
    private enum Mark { PLUS, CAN, BRUSH, PALETTE, RAINBOW }

    /**
     * A white plus, like Bedrock's creative groups and the mods copying them (owner, 6 December
     * 2026: "i liked the suggestion").
     */
    private static final Mark MARK = Mark.PLUS;
    private static final String[] PLUS = {
        ".KKK.",
        "KKWKK",
        "KWWWK",
        "KKWKK",
        ".KKK.",
    };
    private static final String[] CAN = {
        "KKKKK",
        "KrybK",
        "KsssK",
        "KsssK",
        "KKKKK",
    };
    private static final String[] BRUSH = {
        "......KK",
        ".....KhK",
        "....KhHK",
        "...KmMK.",
        "..KmMK..",
        ".KpPK...",
        "KqQK....",
        "KKK.....",
    };
    private static final int[] RAINBOW = {0xFFE03A2E, 0xFFF9801D, 0xFFF2C21B, 0xFF5DBB2F, 0xFF3C8DE0, 0xFF8932B8};
    private static final String[] PALETTE = {
        "..WWWW..",
        ".WrWWyW.",
        "WWWWWWbW",
        "WgWW.WWW",
        ".WWW..W.",
        "..WWW...",
    };

    /** Draws the mark over the item drawn at x, y (its 16 by 16 pixels). */
    private static void swatch(GuiGraphics graphics, int x, int y) {
        if (MARK == Mark.PLUS) {
            for (int row = 0; row < PLUS.length; row++) {
                for (int col = 0; col < PLUS[row].length(); col++) {
                    char c = PLUS[row].charAt(col);
                    if (c == 'K' || c == 'W') {
                        int px = x + 16 - PLUS[row].length() + col;
                        graphics.fill(px, y + row, px + 1, y + row + 1, c == 'K' ? 0xFF1A1A1A : 0xFFFFFFFF);
                    }
                }
            }
            return;
        }
        if (MARK == Mark.CAN) {
            for (int row = 0; row < CAN.length; row++) {
                for (int col = 0; col < CAN[row].length(); col++) {
                    int colour = switch (CAN[row].charAt(col)) {
                        case 'K' -> 0xFF1A1A1A;
                        case 'r' -> 0xFFE03A2E;
                        case 'y' -> 0xFFF2C21B;
                        case 'b' -> 0xFF3C8DE0;
                        case 's' -> 0xFFC8C8C8;
                        default -> 0;
                    };
                    if (colour != 0) {
                        graphics.fill(x + 16 - CAN[row].length() + col, y + row,
                            x + 17 - CAN[row].length() + col, y + row + 1, colour);
                    }
                }
            }
            return;
        }
        if (MARK == Mark.BRUSH) {
            for (int row = 0; row < BRUSH.length; row++) {
                for (int col = 0; col < BRUSH[row].length(); col++) {
                    int colour = switch (BRUSH[row].charAt(col)) {
                        case 'K' -> 0xFF1A1A1A;
                        case 'h' -> 0xFFC48C4A;
                        case 'H' -> 0xFF8C5A28;
                        case 'm' -> 0xFFE1E1E1;
                        case 'M' -> 0xFF8C8C8C;
                        case 'p' -> 0xFFF2C21B;
                        case 'P', 'q' -> 0xFFE03A2E;
                        case 'Q' -> 0xFFAA1E19;
                        default -> 0;
                    };
                    if (colour != 0) {
                        graphics.fill(x + 8 + col, y + row, x + 9 + col, y + row + 1, colour);
                    }
                }
            }
            return;
        }
        if (MARK == Mark.RAINBOW) {
            int size = 7;
            for (int row = 0; row < size; row++) {
                for (int col = 16 - size + row; col < 16; col++) {
                    int band = col - (16 - size) - row;
                    int colour = band == 0 ? 0xFF1A1A1A : RAINBOW[Math.min(band - 1, RAINBOW.length - 1)];
                    graphics.fill(x + col, y + row, x + col + 1, y + row + 1, colour);
                }
            }
            return;
        }
        for (int row = 0; row < PALETTE.length; row++) {
            for (int col = 0; col < PALETTE[row].length(); col++) {
                int colour = switch (PALETTE[row].charAt(col)) {
                    case 'W' -> 0xFFC4965A;
                    case 'r' -> 0xFFE03A2E;
                    case 'y' -> 0xFFF2C21B;
                    case 'b' -> 0xFF3C8DE0;
                    case 'g' -> 0xFF5DBB2F;
                    default -> 0;
                };
                if (colour != 0) {
                    graphics.fill(x + 8 + col, y + row, x + 9 + col, y + row + 1, colour);
                }
            }
        }
    }

    /** A hint line on a painted item in a creative tab. */
    public static void onTooltip(ItemTooltipEvent event) {
        if (open != null || !(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen screen)
            || pickableSlot(screen) == null || versionsOf(event.getItemStack().getItem()) == null) {
            return;
        }
        String button = ClientConfig.COLOUR_PICKER_BUTTON.get().name().toLowerCase(java.util.Locale.ROOT);
        event.getToolTip().add(Component.translatable("gui." + CreateConstructionSite.MODID + ".colour_picker.hint." + button)
            .withStyle(ChatFormatting.GRAY));
    }
}

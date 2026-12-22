package ru.minepolis.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import ru.minepolis.client.network.CosmeticsClientState;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.common.cosmetics.AccessoryCatalog;
import ru.minepolis.common.cosmetics.AccessoryDefinition;
import ru.minepolis.common.cosmetics.AccessoryType;

import java.util.List;

/**
 * Compact cosmetics shop and collection with a live player fitting-room preview.
 * Preview effects are client-only and never create entities or network traffic.
 */
public final class CosmeticsScreen extends Screen {
    private static final ResourceLocation UI_FONT =
            ResourceLocation.fromNamespaceAndPath("minepolis_client", "inter");
    private static final int PANEL_WIDTH = 580;
    private static final int PANEL_HEIGHT = 340;
    private static final int ROW_HEIGHT = 31;
    private static final int VISIBLE_ROWS = 8;
    private static final int LIST_WIDTH = 238;
    private static final int PREVIEW_GAP = 10;

    private final boolean collectionOnly;
    private int left;
    private int top;
    private int selectedIndex;
    private int scrollOffset;
    private float playerYaw;
    private boolean draggingPreview;
    private double lastDragX;

    public CosmeticsScreen() { this(false); }

    public CosmeticsScreen(boolean collectionOnly) {
        super(Component.literal(collectionOnly ? "MinePolis Collection" : "MinePolis Cosmetics"));
        this.collectionOnly = collectionOnly;
    }

    @Override
    protected void init() {
        left = (width - PANEL_WIDTH) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        EconomyClientNetwork.requestCosmeticsCollection();
    }

    private List<AccessoryDefinition> visibleCatalog() {
        if (!collectionOnly) return AccessoryCatalog.all();
        return AccessoryCatalog.all().stream()
                .filter(item -> CosmeticsClientState.isOwned(item.id())
                        || CosmeticsClientState.isEquipped(item.id()))
                .toList();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Preserve the world behind the compact fitting-room window.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;
        int listRight = left + LIST_WIDTH;
        int previewLeft = listRight + PREVIEW_GAP;
        int previewRight = right - 12;
        int previewTop = top + 43;
        int previewBottom = bottom - 43;

        graphics.fill(left, top, right, bottom, 0xF5080808);
        graphics.fill(left, top, right, top + 34, 0xFF151515);
        graphics.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, 0xFFE6E6E6);
        graphics.drawString(font, ui(collectionOnly ? "MINEPOLIS  /  МОЯ КОЛЛЕКЦИЯ"
                : "MINEPOLIS  /  МАГАЗИН АКСЕССУАРОВ"), left + 13, top + 12, 0xFFFFFFFF, false);
        graphics.drawString(font, ui("ESC — назад"), right - 82, top + 12, 0xFF999999, false);

        List<AccessoryDefinition> catalog = visibleCatalog();
        selectedIndex = catalog.isEmpty() ? 0 : Math.max(0, Math.min(selectedIndex, catalog.size() - 1));
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int index = scrollOffset + row;
            if (index >= catalog.size()) break;
            AccessoryDefinition item = catalog.get(index);
            int y = top + 42 + row * ROW_HEIGHT;
            boolean selected = index == selectedIndex;
            graphics.fill(left + 9, y, listRight, y + ROW_HEIGHT - 2,
                    selected ? 0xFF303030 : 0xFF141414);
            graphics.renderItem(CosmeticPreviewItems.iconFor(item), left + 14, y + 6);
            graphics.drawString(font, ui(item.displayName()), left + 37, y + 4, 0xFFF4F4F4, false);
            graphics.drawString(font, ui(rarityName(item)), left + 37, y + 17, rarityColor(item), false);
            if (!collectionOnly) {
                graphics.drawString(font, ui(item.priceInArcons() + " ✦"),
                        listRight - 49, y + 10, 0xFFE5D9B4, false);
            }
            if (CosmeticsClientState.isEquipped(item.id())) {
                graphics.drawString(font, ui("НАДЕТО"), listRight - 51, y + 18, 0xFFFFFFFF, false);
            } else if (CosmeticsClientState.isOwned(item.id())) {
                graphics.drawString(font, ui("КУПЛЕНО"), listRight - 55, y + 18, 0xFFBEBEBE, false);
            }
        }

        graphics.fill(previewLeft, previewTop, previewRight, previewBottom, 0xFF0D0D0D);
        graphics.renderOutline(previewLeft, previewTop, previewRight - previewLeft,
                previewBottom - previewTop, 0xFF555555);

        if (catalog.isEmpty()) {
            graphics.drawCenteredString(font, ui(CosmeticsClientState.loading()
                    ? "ЗАГРУЗКА КОЛЛЕКЦИИ..." : "КОЛЛЕКЦИЯ ПОКА ПУСТА"),
                    (previewLeft + previewRight) / 2, previewTop + 112, 0xFFAAAAAA);
        } else {
            AccessoryDefinition selected = catalog.get(selectedIndex);
            int centerX = (previewLeft + previewRight) / 2;
            int centerY = previewTop + 143;
            graphics.drawCenteredString(font, ui(selected.displayName()), centerX, previewTop + 8, 0xFFFFFFFF);

            graphics.enableScissor(previewLeft + 2, previewTop + 25, previewRight - 2, previewBottom - 2);
            drawAccessoryPreview(graphics, selected, centerX, centerY,
                    (System.currentTimeMillis() % 60000L) / 1000.0F);

            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                // InventoryScreen uses the supplied mouse position to calculate model yaw/pitch.
                int rotationMouseX = centerX + Math.round(playerYaw * 2.0F);
                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        graphics, centerX - 72, previewTop + 27, centerX + 72, previewBottom - 3,
                        68, 0.0F, rotationMouseX, previewTop + 106, minecraft.player);
            }
            graphics.disableScissor();

            graphics.drawCenteredString(font, ui("Зажмите и ведите мышью, чтобы повернуть персонажа"),
                    centerX, previewBottom - 14, 0xFF999999);

            String action = CosmeticsClientState.isEquipped(selected.id()) ? "СНЯТЬ"
                    : CosmeticsClientState.isOwned(selected.id()) ? "НАДЕТЬ" : "КУПИТЬ";
            int buttonLeft = right - 126;
            graphics.fill(buttonLeft, bottom - 32, right - 12, bottom - 10, 0xFFEAEAEA);
            graphics.drawCenteredString(font, ui(action), (buttonLeft + right - 12) / 2,
                    bottom - 25, 0xFF080808);
        }

        graphics.fill(left + 9, bottom - 32, left + 118, bottom - 10, 0xFF171717);
        graphics.drawCenteredString(font, ui("← В МЕНЮ"), left + 63, bottom - 25, 0xFFFFFFFF);
        graphics.drawString(font, ui(CosmeticsClientState.loading() ? "Загрузка..."
                : statusText(CosmeticsClientState.lastStatus())), left + 130, bottom - 25, 0xFF999999);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** Draws an accessory-specific lightweight preview around the actual player model. */
    private static void drawAccessoryPreview(GuiGraphics g, AccessoryDefinition item,
                                             int cx, int cy, float time) {
        AccessoryType type = item.type();
        String id = item.id();
        if (type == AccessoryType.HEAD) {
            int haloY = cy - 103;
            int radius = id.contains("horn") ? 19 : 23;
            drawEllipse(g, cx, haloY, radius, 5, 0xDDEFD18A, 48, time * 0.25F);
            if (id.contains("crown") || id.contains("wreath")) {
                for (int i = 0; i < 7; i++) {
                    double a = Math.PI * 2 * i / 7.0;
                    int x = cx + (int) (Math.cos(a) * 22);
                    int y = haloY + (int) (Math.sin(a) * 5);
                    g.fill(x - 2, y - 3, x + 3, y + 2, 0xFFE7B7D7);
                }
            }
            return;
        }
        if (type == AccessoryType.AURA) {
            drawEllipse(g, cx, cy + 10, 56, 22, 0x55B58CFF, 56, time);
            drawEllipse(g, cx, cy + 10, 43, 16, 0x8895CFFF, 48, -time * 0.7F);
            return;
        }
        if (type == AccessoryType.BACK) {
            // Soft wing/cloak silhouette behind the player, kept deliberately subtle.
            int color = id.contains("dragon") ? 0x997D4A55 : 0x998DAED8;
            g.fill(cx - 65, cy - 38, cx - 31, cy + 22, color);
            g.fill(cx + 31, cy - 38, cx + 65, cy + 22, color);
            for (int i = 0; i < 4; i++) {
                int y = cy - 30 + i * 13;
                g.fill(cx - 61 + i * 5, y, cx - 32, y + 3, 0x667FFFFFF);
                g.fill(cx + 32, y, cx + 61 - i * 5, y + 3, 0x667FFFFFF);
            }
            return;
        }
        if (type == AccessoryType.PET) {
            // A clear companion marker beside the player instead of a spinning spawn-egg proxy.
            int px = cx + 58 + (int) (Math.sin(time * 1.8F) * 3);
            int py = cy + 31 + (int) (Math.sin(time * 2.5F) * 4);
            g.fill(px - 10, py - 11, px + 10, py + 9, 0xFFB7A7D8);
            g.fill(px - 6, py - 15, px + 6, py - 8, 0xFFD8C9EC);
            g.fill(px - 6, py - 5, px - 3, py - 2, 0xFF28202D);
            g.fill(px + 3, py - 5, px + 6, py - 2, 0xFF28202D);
            return;
        }
        if (type == AccessoryType.ORBITAL || type == AccessoryType.TRAIL
                || type == AccessoryType.PARTICLE_EFFECT) {
            int count = id.contains("petal") || id.contains("cherry") || id.contains("autumn") ? 10 : 8;
            for (int i = 0; i < count; i++) {
                float angle = time * (id.contains("spiral") ? 1.1F : 0.55F)
                        + (float) (Math.PI * 2.0 * i / count);
                float radius = 39 + (float) Math.sin(time + i) * 7;
                int x = cx + (int) (Math.cos(angle) * radius);
                int y = cy + (int) (Math.sin(angle) * (radius * 1.35F));
                int color = id.contains("fire") ? 0xFFFFB45C
                        : id.contains("ice") || id.contains("snow") ? 0xFFBCEBFF
                        : id.contains("petal") || id.contains("cherry") ? 0xFFFFB9D2
                        : 0xFFE9D68E;
                g.fill(x - 2, y - 3, x + 3, y + 2, color);
            }
        }
    }

    private static void drawEllipse(GuiGraphics g, int cx, int cy, int rx, int ry,
                                    int color, int points, float phase) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points + phase;
            int x = cx + (int) (Math.cos(a) * rx);
            int y = cy + (int) (Math.sin(a) * ry);
            g.fill(x, y, x + 2, y + 2, color);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int bottom = top + PANEL_HEIGHT;
            if (mouseX >= left + 9 && mouseX <= left + 118
                    && mouseY >= bottom - 34 && mouseY <= bottom - 8) {
                returnToSystemMenu();
                return true;
            }
            int previewLeft = left + LIST_WIDTH + PREVIEW_GAP;
            int previewRight = left + PANEL_WIDTH - 12;
            if (mouseX >= previewLeft && mouseX <= previewRight
                    && mouseY >= top + 43 && mouseY <= bottom - 43) {
                draggingPreview = true;
                lastDragX = mouseX;
                return true;
            }
            int rowStart = top + 42;
            if (mouseX >= left + 9 && mouseX <= left + LIST_WIDTH
                    && mouseY >= rowStart && mouseY < rowStart + VISIBLE_ROWS * ROW_HEIGHT) {
                int row = (int) ((mouseY - rowStart) / ROW_HEIGHT);
                int index = scrollOffset + row;
                if (index < visibleCatalog().size()) selectedIndex = index;
                return true;
            }
            int buttonLeft = left + PANEL_WIDTH - 126;
            List<AccessoryDefinition> catalog = visibleCatalog();
            if (!catalog.isEmpty() && mouseX >= buttonLeft && mouseX <= left + PANEL_WIDTH - 12
                    && mouseY >= bottom - 35 && mouseY <= bottom - 8) {
                AccessoryDefinition selected = catalog.get(Math.min(selectedIndex, catalog.size() - 1));
                if (CosmeticsClientState.isEquipped(selected.id())) EconomyClientNetwork.unequipCosmetic();
                else if (CosmeticsClientState.isOwned(selected.id())) EconomyClientNetwork.equipCosmetic(selected.id());
                else EconomyClientNetwork.purchaseCosmetic(selected.id());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingPreview && button == 0) {
            playerYaw = Math.max(-65.0F, Math.min(65.0F,
                    playerYaw + (float) ((mouseX - lastDragX) * 1.15D)));
            lastDragX = mouseX;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, visibleCatalog().size() - VISIBLE_ROWS);
        scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(verticalAmount)));
        selectedIndex = Math.max(scrollOffset,
                Math.min(selectedIndex, Math.max(0, scrollOffset + VISIBLE_ROWS - 1)));
        return true;
    }

    private static Component ui(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(UI_FONT));
    }

    private void returnToSystemMenu() {
        Minecraft.getInstance().setScreen(new EconomyScreen(collectionOnly ? 6 : 5));
    }

    @Override
    public void onClose() { returnToSystemMenu(); }

    private static String rarityName(AccessoryDefinition item) {
        return switch (item.rarity()) {
            case COMMON -> "Обычный";
            case RARE -> "Редкий";
            case EPIC -> "Эпический";
            case LEGENDARY -> "Легендарный";
        };
    }

    private static int rarityColor(AccessoryDefinition item) {
        return switch (item.rarity()) {
            case COMMON -> 0xFFB7C0CC;
            case RARE -> 0xFF72B7FF;
            case EPIC -> 0xFFBD8BFF;
            case LEGENDARY -> 0xFFFFC96B;
        };
    }

    private static String statusText(String status) {
        if (status == null) return "";
        return switch (status) {
            case "SUCCESS" -> "Операция выполнена";
            case "INSUFFICIENT_FUNDS" -> "Недостаточно Арконов";
            case "ALREADY_OWNED" -> "Этот аксессуар уже куплен";
            case "NOT_OWNED" -> "Сначала необходимо купить аксессуар";
            case "ACCOUNT_NOT_FOUND" -> "Счёт игрока не найден";
            case "UNKNOWN_ACCESSORY" -> "Аксессуар не найден";
            case "FAILED" -> "Не удалось выполнить операцию";
            case "server_channel_unavailable" -> "Сервер не поддерживает косметику";
            case "not_connected" -> "Нет подключения к серверу";
            default -> status;
        };
    }
}

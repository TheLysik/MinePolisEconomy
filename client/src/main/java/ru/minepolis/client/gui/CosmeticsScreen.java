package ru.minepolis.client.gui;

import net.minecraft.Util;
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

import java.util.List;

/** Cosmetics shop and collection, opened only from the MinePolis system menu. */
public final class CosmeticsScreen extends Screen {
    private static final ResourceLocation UI_FONT = ResourceLocation.fromNamespaceAndPath("minepolis_client", "inter");
    private static final int PANEL_WIDTH = 640;
    private static final int PANEL_HEIGHT = 360;
    private static final int ROW_HEIGHT = 34;
    private static final int VISIBLE_ROWS = 7;

    private final boolean collectionOnly;
    private int left;
    private int top;
    private int selectedIndex;
    private int scrollOffset;
    private float orbitRotation;
    private boolean draggingPreview;
    private double lastDragX;

    public CosmeticsScreen() {
        this(false);
    }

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
        // No vanilla dark overlay or blurred world background: keep the preview readable.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;
        graphics.fill(left, top, right, bottom, 0xFF080808);
        graphics.fill(left, top, right, top + 36, 0xFF121212);
        graphics.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, 0xFFFFFFFF);
        graphics.drawString(font, ui(collectionOnly ? "MINEPOLIS  /  МОЯ КОЛЛЕКЦИЯ"
                : "MINEPOLIS  /  МАГАЗИН АКСЕССУАРОВ"), left + 14, top + 13, 0xFFFFFFFF, false);
        graphics.drawString(font, ui("ESC — назад"), right - 86, top + 13, 0xFF999999, false);

        List<AccessoryDefinition> catalog = visibleCatalog();
        int listRight = left + 278;
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int index = scrollOffset + row;
            if (index >= catalog.size()) break;
            AccessoryDefinition item = catalog.get(index);
            int y = top + 45 + row * ROW_HEIGHT;
            boolean selected = index == selectedIndex;
            graphics.fill(left + 10, y, listRight, y + ROW_HEIGHT - 2,
                    selected ? 0xFF292929 : 0xFF111111);
            graphics.renderItem(CosmeticPreviewItems.iconFor(item), left + 16, y + 7);
            graphics.drawString(font, ui(item.displayName()), left + 40, y + 5, 0xFFF5F5F5, false);
            graphics.drawString(font, ui(rarityName(item)), left + 40, y + 18, rarityColor(item), false);
            if (!collectionOnly) {
                graphics.drawString(font, ui(item.priceInArcons() + " ✦"), left + 214, y + 12, 0xFFE0E0E0, false);
            }
            if (CosmeticsClientState.isEquipped(item.id()))
                graphics.drawString(font, ui("НАДЕТО"), listRight - font.width("НАДЕТО") - 8,
                        y + 12, 0xFFE0E0E0, false);
            else if (CosmeticsClientState.isOwned(item.id()))
                graphics.drawString(font, ui("КУПЛЕНО"), listRight - font.width("КУПЛЕНО") - 8,
                        y + 12, 0xFFBEBEBE, false);
        }

        int previewLeft = left + 292;
        int previewRight = right - 12;
        int previewTop = top + 45;
        int previewBottom = bottom - 43;
        graphics.fill(previewLeft, previewTop, previewRight, previewBottom, 0xFF0A0A0A);
        graphics.renderOutline(previewLeft, previewTop, previewRight - previewLeft,
                previewBottom - previewTop, 0xFF777777);

        if (catalog.isEmpty()) {
            graphics.drawCenteredString(font, ui(CosmeticsClientState.loading()
                    ? "ЗАГРУЗКА КОЛЛЕКЦИИ..." : "КОЛЛЕКЦИЯ ПОКА ПУСТА"),
                    (previewLeft + previewRight) / 2, top + 160, 0xFFAAAAAA);
        } else {
            selectedIndex = Math.max(0, Math.min(selectedIndex, catalog.size() - 1));
            AccessoryDefinition selected = catalog.get(selectedIndex);
            graphics.drawCenteredString(font, ui(selected.displayName()),
                    (previewLeft + previewRight) / 2, previewTop + 9, 0xFFFFFFFF);

            // Clip all preview elements to the preview viewport. The player is larger;
            // the selected accessory proxy travels around the player in a controlled orbit.
            graphics.enableScissor(previewLeft + 2, previewTop + 28, previewRight - 2, previewBottom - 2);
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                int centerX = (previewLeft + previewRight) / 2;
                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        graphics, centerX - 72, previewTop + 31, centerX + 72, previewBottom - 5,
                        64, 0.0F, centerX, previewTop + 95, minecraft.player);
            }

            orbitRotation = (orbitRotation + partialTick * 1.6F) % 360.0F;
            int centerX = (previewLeft + previewRight) / 2;
            int centerY = previewTop + 143;
            drawOrbitEffect(graphics, centerX, centerY, 76, 56, orbitRotation);

            graphics.disableScissor();

            graphics.drawCenteredString(font, ui("Перетаскивайте мышью, чтобы вращать эффект"),
                    (previewLeft + previewRight) / 2, previewBottom - 15, 0xFF999999);
            String action;
            if (CosmeticsClientState.isEquipped(selected.id())) action = "СНЯТЬ";
            else if (CosmeticsClientState.isOwned(selected.id())) action = "НАДЕТЬ";
            else action = "КУПИТЬ";
            int buttonLeft = right - 142;
            graphics.fill(buttonLeft, bottom - 33, right - 12, bottom - 10, 0xFFEAEAEA);
            graphics.drawCenteredString(font, ui(action), buttonLeft + 65, bottom - 25, 0xFF080808);
        }

        graphics.fill(left + 10, bottom - 33, left + 148, bottom - 10, 0xFF141414);
        graphics.drawCenteredString(font, ui("← В МЕНЮ"), left + 79, bottom - 25, 0xFFFFFFFF);
        graphics.drawString(font, ui(CosmeticsClientState.loading() ? "Загрузка коллекции..."
                : statusText(CosmeticsClientState.lastStatus())), left + 160, bottom - 25, 0xFF999999);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** Draws a lightweight animated aura preview instead of orbiting vanilla item icons. */
    private static void drawOrbitEffect(GuiGraphics graphics, int centerX, int centerY,
                                        int radiusX, int radiusY, float rotation) {
        for (int ring = 0; ring < 3; ring++) {
            double phase = Math.toRadians(rotation * (ring % 2 == 0 ? 1.0F : -0.72F) + ring * 37.0F);
            int rx = radiusX - ring * 13;
            int ry = radiusY - ring * 10;
            int points = 64;
            for (int i = 0; i < points; i++) {
                double angle = phase + Math.PI * 2.0D * i / points;
                int px = centerX + (int) Math.round(Math.cos(angle) * rx);
                int py = centerY + (int) Math.round(Math.sin(angle) * ry);
                int alpha = ring == 0 ? 150 : (ring == 1 ? 105 : 75);
                graphics.fill(px, py, px + 2, py + 2, (alpha << 24) | 0x00FFFFFF);
            }
            double orbAngle = phase * (ring + 1.0D);
            int orbX = centerX + (int) Math.round(Math.cos(orbAngle) * rx);
            int orbY = centerY + (int) Math.round(Math.sin(orbAngle) * ry);
            graphics.fill(orbX - 2, orbY - 2, orbX + 3, orbY + 3, 0xFFFFFFFF);
        }
        graphics.fill(centerX - 2, centerY - 2, centerX + 2, centerY + 2, 0xFFEAEAEA);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int bottom = top + PANEL_HEIGHT;
            if (mouseX >= left + 10 && mouseX <= left + 148
                    && mouseY >= bottom - 34 && mouseY <= bottom - 8) {
                returnToSystemMenu();
                return true;
            }

            int previewLeft = left + 292;
            int previewRight = left + PANEL_WIDTH - 12;
            if (mouseX >= previewLeft && mouseX <= previewRight
                    && mouseY >= top + 45 && mouseY <= bottom - 43) {
                draggingPreview = true;
                lastDragX = mouseX;
                return true;
            }

            int rowStart = top + 45;
            if (mouseX >= left + 10 && mouseX <= left + 278
                    && mouseY >= rowStart && mouseY < rowStart + VISIBLE_ROWS * ROW_HEIGHT) {
                int row = (int) ((mouseY - rowStart) / ROW_HEIGHT);
                int index = scrollOffset + row;
                if (index < visibleCatalog().size()) selectedIndex = index;
                return true;
            }

            int buttonLeft = left + PANEL_WIDTH - 142;
            if (!visibleCatalog().isEmpty() && mouseX >= buttonLeft && mouseX <= left + PANEL_WIDTH - 12
                    && mouseY >= bottom - 35 && mouseY <= bottom - 8) {
                AccessoryDefinition selected = visibleCatalog().get(selectedIndex);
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
            orbitRotation = (orbitRotation + (float) ((mouseX - lastDragX) * 1.8D)) % 360.0F;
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
        selectedIndex = Math.max(scrollOffset, Math.min(selectedIndex, Math.max(0, scrollOffset + VISIBLE_ROWS - 1)));
        return true;
    }

    private static Component ui(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(UI_FONT));
    }

    private void returnToSystemMenu() {
        Minecraft.getInstance().setScreen(new EconomyScreen(collectionOnly ? 6 : 5));
    }

    @Override
    public void onClose() {
        returnToSystemMenu();
    }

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
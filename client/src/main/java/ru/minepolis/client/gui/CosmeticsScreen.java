package ru.minepolis.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ru.minepolis.client.network.CosmeticsClientState;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.common.cosmetics.AccessoryCatalog;
import ru.minepolis.common.cosmetics.AccessoryDefinition;
import ru.minepolis.common.cosmetics.AccessoryType;

import java.util.List;

/**
 * Lightweight cosmetics shop. The preview uses Minecraft's item model renderer,
 * so the representative model is rendered in 3D without spawning a world entity.
 */
public final class CosmeticsScreen extends Screen {
    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 330;
    private static final int ROW_HEIGHT = 34;
    private static final int VISIBLE_ROWS = 7;

    private int left;
    private int top;
    private int selectedIndex;
    private int scrollOffset;

    public CosmeticsScreen() {
        super(Component.literal("MinePolis Cosmetics"));
    }

    @Override
    protected void init() {
        left = (width - PANEL_WIDTH) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        EconomyClientNetwork.requestCosmeticsCollection();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xB8000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;
        graphics.fill(left, top, right, bottom, 0xFF101319);
        graphics.fill(left, top, right, top + 34, 0xFF080A0E);
        graphics.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, 0xFF65758A);
        graphics.drawString(font, "MINEPOLIS  /  АКСЕССУАРЫ", left + 14, top + 12, 0xFFFFFFFF, false);
        graphics.drawString(font, "K — открыть магазин", right - 132, top + 12, 0xFF9BA7B7, false);

        List<AccessoryDefinition> catalog = AccessoryCatalog.all();
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int index = scrollOffset + row;
            if (index >= catalog.size()) break;
            AccessoryDefinition item = catalog.get(index);
            int y = top + 44 + row * ROW_HEIGHT;
            boolean selected = index == selectedIndex;
            graphics.fill(left + 10, y, left + 278, y + ROW_HEIGHT - 2,
                    selected ? 0xFF26384B : 0xFF191F28);
            graphics.renderItem(iconFor(item.type()), left + 16, y + 7);
            graphics.drawString(font, item.displayName(), left + 40, y + 5, 0xFFF2F4F7, false);
            graphics.drawString(font, rarityName(item), left + 40, y + 18, rarityColor(item), false);
            graphics.drawString(font, item.priceInArcons() + " ✦", left + 214, y + 12, 0xFFFFD780, false);
            if (CosmeticsClientState.isEquipped(item.id()))
                graphics.drawString(font, "НАДЕТО", left + 278 - font.width("НАДЕТО") - 8,
                        y + 12, 0xFF75D69A, false);
            else if (CosmeticsClientState.isOwned(item.id()))
                graphics.drawString(font, "КУПЛЕНО", left + 278 - font.width("КУПЛЕНО") - 8,
                        y + 12, 0xFF91BFFF, false);
        }

        int previewLeft = left + 300;
        graphics.fill(previewLeft, top + 44, right - 12, bottom - 42, 0xFF171D26);
        AccessoryDefinition selected = catalog.get(Math.max(0, Math.min(selectedIndex, catalog.size() - 1)));
        graphics.drawCenteredString(font, selected.displayName(), previewLeft + 124, top + 54, 0xFFFFFFFF);

        // A 3D-rendered Minecraft model is used as the current preview asset.
        // Unique cosmetic geometry will replace these representative item models as assets are added.
        ItemStack preview = iconFor(selected.type());
        graphics.pose().pushPose();
        graphics.pose().translate(previewLeft + 116, top + 132, 200);
        graphics.pose().scale(4.0F, 4.0F, 1.0F);
        graphics.renderItem(preview, 0, 0);
        graphics.pose().popPose();

        if (Minecraft.getInstance().player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    graphics, previewLeft + 58, top + 160, previewLeft + 190, top + 285,
                    38, 0.0F, mouseX, mouseY, Minecraft.getInstance().player);
        }

        graphics.drawCenteredString(font, "Предпросмотр 3D-модели", previewLeft + 124, bottom - 55, 0xFFB5C0CF);
        graphics.drawString(font, CosmeticsClientState.loading() ? "Загрузка коллекции..."
                : statusText(CosmeticsClientState.lastStatus()), left + 14, bottom - 25, 0xFFB5C0CF);

        String action;
        if (CosmeticsClientState.isEquipped(selected.id())) action = "СНЯТЬ";
        else if (CosmeticsClientState.isOwned(selected.id())) action = "НАДЕТЬ";
        else action = "КУПИТЬ";
        int buttonLeft = right - 142;
        graphics.fill(buttonLeft, bottom - 32, right - 12, bottom - 10, 0xFF315D85);
        graphics.drawCenteredString(font, action, buttonLeft + 65, bottom - 25, 0xFFFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        int rowStart = top + 44;
        if (mouseX >= left + 10 && mouseX <= left + 288
                && mouseY >= rowStart && mouseY < rowStart + VISIBLE_ROWS * ROW_HEIGHT) {
            int row = (int) ((mouseY - rowStart) / ROW_HEIGHT);
            int index = scrollOffset + row;
            if (index < AccessoryCatalog.size()) selectedIndex = index;
            return true;
        }

        int bottom = top + PANEL_HEIGHT;
        int buttonLeft = left + PANEL_WIDTH - 142;
        if (mouseX >= buttonLeft && mouseX <= left + PANEL_WIDTH - 12
                && mouseY >= bottom - 34 && mouseY <= bottom - 8) {
            AccessoryDefinition selected = AccessoryCatalog.all().get(selectedIndex);
            if (CosmeticsClientState.isEquipped(selected.id())) EconomyClientNetwork.unequipCosmetic();
            else if (CosmeticsClientState.isOwned(selected.id())) EconomyClientNetwork.equipCosmetic(selected.id());
            else EconomyClientNetwork.purchaseCosmetic(selected.id());
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, AccessoryCatalog.size() - VISIBLE_ROWS);
        scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(verticalAmount)));
        selectedIndex = Math.max(scrollOffset, Math.min(selectedIndex, scrollOffset + VISIBLE_ROWS - 1));
        return true;
    }

    private static ItemStack iconFor(AccessoryType type) {
        Item item = switch (type) {
            case AURA -> Items.AMETHYST_SHARD;
            case PARTICLE_EFFECT -> Items.GLOWSTONE_DUST;
            case HEAD -> Items.GOLDEN_HELMET;
            case BACK -> Items.ELYTRA;
            case PET -> Items.ALLAY_SPAWN_EGG;
            case TRAIL -> Items.FIREWORK_ROCKET;
            case HAND -> Items.TOTEM_OF_UNDYING;
            case ORBITAL -> Items.END_CRYSTAL;
        };
        return new ItemStack(item);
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

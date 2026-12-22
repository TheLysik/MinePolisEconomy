package ru.minepolis.client.gui;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.client.network.EconomyClientState;
import ru.minepolis.common.CurrencyFormatter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import ru.minepolis.common.EconomyMessage;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Main MinePolis window. Navigation is deliberately independent from the
 * economy features so city sections (including the metro scheme) stay present
 * while their server-backed functionality is developed.
 */
public final class EconomyScreen extends Screen {

    private static final ResourceLocation UI_FONT = ResourceLocation.fromNamespaceAndPath("minepolis_client", "inter");
    private static final int PANEL_COLOR = 0xFF050505;
    private static final float COMPACT_LAYOUT_SCALE = 0.82F;
    private static final int HEADER_COLOR = 0xFF000000;
    private static final int SIDEBAR_COLOR = 0xFF080808;
    private static final int ACCENT_COLOR = 0xFF9BCBFF;
    private static final int TEXT_COLOR = 0xFFF4F5F7;
    private static final int MUTED_COLOR = 0xFFB0B5BE;
        private static final int BORDER_COLOR = 0xFFFFFFFF;
    private static final int[] SECTION_COLORS = {
            0xFF65D6A0, 0xFF73B7FF, 0xFFFFC96B, 0xFFB99AFF, 0xFF65D6A0,
            0xFFFFC96B, 0xFFB99AFF, 0xFFFFB45C, 0xFF73B7FF, 0xFFFFD166
    };
    private static final int SIDEBAR_WIDTH = 164;
    private static final int NAV_ROW_HEIGHT = 27;
    private static final int CORNER_RADIUS = 28;
    private static final long OPEN_ANIMATION_MS = 620L;
    private static final long CLOSE_ANIMATION_MS = 520L;
    private static final int OUTLINE_THICKNESS = 1;
    private static final DateTimeFormatter HISTORY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yy HH:mm").withZone(ZoneId.systemDefault());

    private static final List<Section> SECTIONS = List.of(
            new Section("Мой баланс", "Ваш счёт и доступные средства.", "ФИНАНСЫ"),
            new Section("Переводы", "Перевод Арконов другим игрокам.", "ФИНАНСЫ"),
            new Section("Банк", "Перемещайте Арконы между кошельком и банковским счётом.", "ФИНАНСЫ"),
            new Section("Контракты", "Задания игроков и получение наград.", "ГОРОД"),
            new Section("Недвижимость (Скоро)", "Раздел недвижимости готовится к запуску.", "ГОРОД"),
            new Section("Схема метро", "Линии, станции и маршруты MinePolis.", "ГОРОД"),
            new Section("История операций", "Все поступления и расходы по счёту.", "ФИНАНСЫ"),
            new Section("Магазин аксессуаров", "Косметические эффекты для персонажа.", "КОЛЛЕКЦИЯ"),
            new Section("Моя коллекция", "Ваши приобретённые аксессуары.", "КОЛЛЕКЦИЯ"),
            new Section("Ограниченные предложения", "Эксклюзивные аксессуары с фиксированным тиражом.", "КОЛЛЕКЦИЯ")
    );

    private int panelWidth;
    private int panelHeight;
    private int left;
    private int top;
    private int activeSection;
    private final float[] hoverProgress = new float[SECTIONS.size()];
    private long openedAt;
    private long closingAt;
    private float closingStartProgress;
    private boolean closing;
    private int selectedPlayerIndex = -1;
    private int playerScroll;
    private String transferAmount = "";
    private boolean transferAmountFocused;
    private boolean transferConfirm;
    private String bankAmount = "";
    private boolean bankAmountFocused;
    private int contractFilter;
    private boolean contractCreateMode;
    private int contractInputFocus = -1;
    private String contractTitle = "";
    private String contractDescription = "";
    private String contractReward = "";
    private int metroPanX;
    private int metroPanY;
    private float metroZoom = 1.0F;
    private boolean metroDragging;
    private int cosmeticRarityFilter;
    private int cosmeticScroll;
    private String selectedCosmeticId;
    private int restrictedOfferScroll;

    public EconomyScreen() {
        super(Component.literal("MinePolis"));
    }

    @Override
    protected void init() {
        EconomyClientNetwork.requestBalance();
        openedAt = Util.getMillis();

        // Keep one stable design coordinate system; the complete window scales to the available GUI space.
        panelWidth = 720;
        panelHeight = 400;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;

        // Header controls are drawn manually to keep the same visual language as the portal.
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Explicitly disable the vanilla blurred background for this custom portal.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {

        float progress = getAnimationProgress();
        float scale = getLayoutScale() * (0.001F + 0.999F * progress);
        int uiMouseX = (int) (width / 2.0 + (mouseX - width / 2.0) / scale);
        int uiMouseY = (int) (height / 2.0 + (mouseY - height / 2.0) / scale);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2.0, height / 2.0, 0.0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.pose().translate(-width / 2.0, -height / 2.0, 0.0);

        int right = left + panelWidth;
        int bottom = top + panelHeight;
        int contentX = left + SIDEBAR_WIDTH + 18;
        int contentRight = right - 18;

        drawRoundedRect(graphics, left, top, right, bottom, CORNER_RADIUS, BORDER_COLOR);
        drawRoundedRect(graphics, left + 1, top + 1, right - 1, bottom - 1,
                CORNER_RADIUS - 1, PANEL_COLOR);
        drawTopRoundedSection(graphics, left + 1, top + 1, right - 1, top + 44,
                CORNER_RADIUS - 1, HEADER_COLOR);
        drawBottomRoundedSection(graphics, left + 1, top + 44, left + SIDEBAR_WIDTH,
                bottom - 24, CORNER_RADIUS - 1, SIDEBAR_COLOR);
        graphics.fill(left + SIDEBAR_WIDTH, top + 44,
                left + SIDEBAR_WIDTH + 1, bottom - 30, 0xFFFFFFFF);
        drawHeaderControl(graphics, uiMouseX, uiMouseY, right - 70, top + 7, "↻", true);
        drawHeaderControl(graphics, uiMouseX, uiMouseY, right - 36, top + 9, "×", false);

        drawReadableString(graphics, Component.literal("MINEPOLIS").withStyle(Style.EMPTY.withBold(true)),
                left + 16, top + 8, TEXT_COLOR);
        graphics.drawString(font, "ГОРОДСКАЯ СИСТЕМА", left + 16, top + 26, ACCENT_COLOR);

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            String playerName = font.plainSubstrByWidth(minecraft.player.getName().getString(), 70);
            int identityX = right - 190;
            graphics.drawString(font, playerName, identityX, top + 15, TEXT_COLOR);
            int statusX = identityX + font.width(playerName) + 10;
            graphics.fill(statusX, top + 19, statusX + 5, top + 24, 0xFF65D6A0);
            graphics.drawString(font, "В сети", statusX + 9, top + 15, 0xFF65D6A0);
        }
        graphics.drawString(font, "© MP · MinePolis · 2026/1.0", left + 13, bottom - 16, 0xFF777777);

        renderNavigation(graphics, uiMouseX, uiMouseY);

        Section section = SECTIONS.get(activeSection);
        int contentY = top + 65;
        graphics.drawString(font, section.group(), contentX, contentY - 10, ACCENT_COLOR);
        graphics.drawString(font, section.title(), contentX, contentY + 4, TEXT_COLOR);
        graphics.drawString(font, section.description(), contentX, contentY + 21, MUTED_COLOR);

        if (activeSection == 0) {
            renderBalanceOverview(graphics, contentX, contentY + 46, contentRight, uiMouseX, uiMouseY);
        } else if (activeSection == 5) {
            renderMetro(graphics, contentX, contentY + 46, contentRight, bottom);
        } else if (activeSection == 7 || activeSection == 8) {
            renderCosmetics(graphics, contentX, contentY + 46, contentRight, bottom, uiMouseX, uiMouseY);
        } else if (activeSection == 6) {
            renderHistory(graphics, contentX, contentY + 46, contentRight, bottom);
        } else if (activeSection == 9) {
            renderRestrictedOffers(graphics, contentX, contentY + 46, contentRight, bottom);
        } else if (activeSection == 1) {
            renderTransfers(graphics, contentX, contentY + 46, contentRight, bottom);
        } else if (activeSection == 2) {
            renderBank(graphics, contentX, contentY + 46, contentRight, bottom);
        } else if (activeSection == 3) {
            renderContracts(graphics, contentX, contentY + 46, contentRight, bottom, uiMouseX, uiMouseY);
        } else {
            renderSectionPlaceholder(graphics, contentX, contentY + 46, contentRight, bottom);
        }


        super.render(graphics, uiMouseX, uiMouseY, partialTick);
        graphics.pose().popPose();
    }

    private void renderNavigation(GuiGraphics graphics, int mouseX, int mouseY) {
        int navX = left + 10;
        int navY = top + 53;
        int navWidth = SIDEBAR_WIDTH - 20;

        for (int i = 0; i < SECTIONS.size(); i++) {
            int rowY = navY + i * NAV_ROW_HEIGHT;
            boolean selected = i == activeSection;
            boolean hovered = mouseX >= navX && mouseX < navX + navWidth
                    && mouseY >= rowY && mouseY < rowY + NAV_ROW_HEIGHT - 3;

            float target = hovered ? 1.0F : 0.0F;
            hoverProgress[i] += (target - hoverProgress[i]) * 0.28F;
            int sectionColor = SECTION_COLORS[i];

            // Black navigation surfaces; only the hovered label changes color.
            if (selected) {
                graphics.fill(navX, rowY, navX + 2, rowY + NAV_ROW_HEIGHT - 3, 0xFF777777);
            }
            int color = lerpColor(selected ? TEXT_COLOR : MUTED_COLOR,
                    sectionColor, hoverProgress[i]);
            drawReadableString(graphics,
                    font.plainSubstrByWidth(SECTIONS.get(i).title(), navWidth - 18),
                    navX + 10, rowY + 8, color);
        }
    }

    private void renderBalanceOverview(GuiGraphics graphics, int x, int y, int right,
                                        int mouseX, int mouseY) {
        int cardBottom = y + 104;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 10, x + 3, cardBottom - 10, SECTION_COLORS[0]);
        graphics.drawString(font, "ТЕКУЩИЙ БАЛАНС", x + 14, y + 12, MUTED_COLOR);

        switch (EconomyClientState.status()) {
            case READY -> {
                BigDecimal balance = EconomyClientState.balance();
                String pattern = EconomyClientState.decimalPlaces() == 0
                        ? "#,##0"
                        : "#,##0." + "0".repeat(EconomyClientState.decimalPlaces());
                DecimalFormat format = new DecimalFormat(pattern,
                        DecimalFormatSymbols.getInstance(Locale.US));
                graphics.drawString(font, format.format(balance),
                        x + 14, y + 34, TEXT_COLOR);
                graphics.drawString(font,
                        EconomyClientState.currencySymbol() + "  "
                                + CurrencyFormatter.formatName(balance, EconomyClientState.currencyName()),
                        x + 14, y + 57, ACCENT_COLOR);
                graphics.drawString(font, "Средства доступны для переводов и покупок.",
                        x + 14, y + 79, MUTED_COLOR);
            }
            case LOADING -> {
                graphics.drawString(font, "Загрузка баланса...",
                        x + 14, y + 40, TEXT_COLOR);
                graphics.drawString(font, "Ожидаем ответ сервера MinePolis",
                        x + 14, y + 66, MUTED_COLOR);
            }
            case ERROR -> {
                graphics.drawString(font, "Баланс временно недоступен",
                        x + 14, y + 40, 0xFFFF7777);
                graphics.drawString(font, "Код ошибки: " + EconomyClientState.errorCode(),
                        x + 14, y + 66, MUTED_COLOR);
            }
            case IDLE -> graphics.drawString(font, "Ожидание запроса...",
                    x + 14, y + 40, MUTED_COLOR);
        }

        int shortcutY = y + 116;
        int shortcutBottom = y + 190;
        int gap = 9;
        int cardWidth = (right - x - gap * 2) / 3;
        String[] titles = {"ПЕРЕВОДЫ", "БАНК", "ИСТОРИЯ"};
        String[] descriptions = {"Игрокам онлайн", "Счёт и накопления", "Все операции"};
        int[] colors = {SECTION_COLORS[1], SECTION_COLORS[2], SECTION_COLORS[6]};
        for (int i = 0; i < 3; i++) {
            int cardX = x + i * (cardWidth + gap);
            boolean hovered = mouseX >= cardX && mouseX < cardX + cardWidth
                    && mouseY >= shortcutY && mouseY < shortcutBottom;
            drawCityBanner(graphics, cardX, shortcutY, cardX + cardWidth, shortcutBottom,
                    titles[i], descriptions[i],
                    ResourceLocation.fromNamespaceAndPath("minepolis_client",
                            "textures/gui/banner_" + i + ".png"), colors[i], hovered);
        }
    }

    private void drawCityBanner(GuiGraphics graphics, int x, int y, int right, int bottom,
                                String title, String subtitle, ResourceLocation texture,
                                int accent, boolean hovered) {
        graphics.blit(texture, x, y, 0, 0, right - x, bottom - y, 256, 96);
        graphics.fill(x, y, right, bottom, 0x55000000);
        graphics.fill(x, y + 1, right, y + 2, accent);
        if (hovered) graphics.fill(x, y, right, bottom, 0x22FFFFFF);
        int outline = hovered ? accent : 0xFFFFFFFF;
        graphics.fill(x, y, right, y + 1, outline);
        graphics.fill(x, bottom - 1, right, bottom, outline);
        graphics.fill(x, y, x + 1, bottom, outline);
        graphics.fill(right - 1, y, right, bottom, outline);
        graphics.drawString(font, title, x + 8, y + 9, TEXT_COLOR);
        graphics.drawString(font, subtitle, x + 8, y + 22, 0xFFD4DCE5);
        graphics.drawString(font, "ОТКРЫТЬ  →", x + 8, bottom - 17,
                hovered ? accent : 0xFFE0E5EA);
    }

    private void renderHistory(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 38;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        graphics.drawString(font, "ПОСЛЕДНИЕ ОПЕРАЦИИ", x + 12, y + 9, TEXT_COLOR);

        switch (EconomyClientState.historyStatus()) {
            case IDLE, LOADING -> drawCenteredText(graphics, "Загрузка истории...",
                    (x + right) / 2, y + 92, MUTED_COLOR);
            case ERROR -> drawReadableCenteredString(graphics, "История временно недоступна",
                    (x + right) / 2, y + 92, 0xFFFF8585);
            case READY -> {
                List<EconomyMessage.TransactionEntry> entries = EconomyClientState.history();
                if (entries.isEmpty()) {
                    graphics.drawCenteredString(font, "Операций пока нет",
                            (x + right) / 2, y + 92, MUTED_COLOR);
                } else {
                    for (int i = 0; i < entries.size(); i++) {
                        EconomyMessage.TransactionEntry entry = entries.get(i);
                        int rowY = y + 27 + i * 15;
                        String label = switch (entry.type()) {
                            case "TRANSFER_SENT" -> "Перевод";
                            case "TRANSFER_RECEIVED" -> "Поступление";
                            case "ADMIN_DEPOSIT" -> "Начисление";
                            case "ADMIN_WITHDRAW" -> "Списание";
                            case "BANK_DEPOSIT" -> "Пополнение банка";
                            case "BANK_WITHDRAW" -> "Снятие из банка";
                            case "CONTRACT_ESCROW" -> "Резерв контракта";
                            case "CONTRACT_REWARD" -> "Оплата контракта";
                            case "CONTRACT_REFUND" -> "Возврат контракта";
                            default -> entry.type();
                        };
                        boolean positive = "TRANSFER_RECEIVED".equals(entry.type())
                                || "ADMIN_DEPOSIT".equals(entry.type())
                                || "BANK_WITHDRAW".equals(entry.type())
                                || "CONTRACT_REWARD".equals(entry.type())
                                || "CONTRACT_REFUND".equals(entry.type());
                        int amountColor = positive ? 0xFF65D6A0 : 0xFFFF8585;
                        String other = font.plainSubstrByWidth(entry.counterpartyName(), 112);
                        String amount = (positive ? "+" : "−") + entry.amount() + " " + EconomyClientState.currencySymbol();
                        String date = HISTORY_DATE_FORMAT.format(Instant.ofEpochMilli(entry.createdAtEpochMilli()));
                        graphics.drawString(font, label, x + 12, rowY, TEXT_COLOR);
                        graphics.drawString(font, other, x + 105, rowY, MUTED_COLOR);
                        graphics.drawString(font, date, x + 238, rowY, 0xFF777E88);
                        graphics.drawString(font, font.plainSubstrByWidth(amount, 86),
                                right - 96, rowY, amountColor);
                        if (i < entries.size() - 1)
                            graphics.fill(x + 10, rowY + 13, right - 10, rowY + 14, 0xFF242424);
                    }
                }
            }
        }

        int controlsY = cardBottom - 22;
        int previousX = x + 10;
        int nextX = right - 72;
        drawBorder(graphics, previousX, controlsY, previousX + 58, controlsY + 18, 0xFF555555);
        drawBorder(graphics, nextX, controlsY, nextX + 58, controlsY + 18, 0xFF555555);
        graphics.drawCenteredString(font, "‹ Назад", previousX + 29, controlsY + 5,
                EconomyClientState.historyPage() > 0 ? TEXT_COLOR : 0xFF555555);
        graphics.drawCenteredString(font, "Далее ›", nextX + 29, controlsY + 5,
                EconomyClientState.historyHasNext() ? TEXT_COLOR : 0xFF555555);
        graphics.drawCenteredString(font, "Страница " + (EconomyClientState.historyPage() + 1),
                (x + right) / 2, controlsY + 5, MUTED_COLOR);
    }

    private void renderTransfers(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 38;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        graphics.drawString(font, "НОВЫЙ ПЕРЕВОД", x + 12, y + 9, TEXT_COLOR);

        int listLeft = x + 10;
        int listRight = x + 174;
        int listTop = y + 31;
        graphics.drawString(font, "ИГРОКИ ОНЛАЙН", listLeft + 2, listTop, MUTED_COLOR);
        List<EconomyMessage.PlayerEntry> players = EconomyClientState.onlinePlayers();
        if (EconomyClientState.playersStatus() == EconomyClientState.PlayersStatus.LOADING
                || EconomyClientState.playersStatus() == EconomyClientState.PlayersStatus.IDLE) {
            graphics.drawString(font, "Загрузка списка...", listLeft + 4, listTop + 28, MUTED_COLOR);
        } else if (EconomyClientState.playersStatus() == EconomyClientState.PlayersStatus.ERROR) {
            graphics.drawString(font, "Список недоступен", listLeft + 4, listTop + 28, 0xFFFF8585);
        } else if (players.isEmpty()) {
            graphics.drawString(font, "Нет игроков онлайн", listLeft + 4, listTop + 28, MUTED_COLOR);
        } else {
            int visible = Math.min(6, players.size() - playerScroll);
            for (int i = 0; i < visible; i++) {
                int index = playerScroll + i;
                int rowY = listTop + 18 + i * 21;
                boolean selected = index == selectedPlayerIndex;
                if (selected) graphics.fill(listLeft, rowY - 3, listRight, rowY + 16, 0xFF171717);
                graphics.drawString(font, players.get(index).name(), listLeft + 7, rowY + 2,
                        selected ? 0xFF73B7FF : TEXT_COLOR);
            }
            graphics.drawString(font, (playerScroll + 1) + "–" + (playerScroll + visible)
                    + " / " + players.size(), listLeft + 4, y + 177, MUTED_COLOR);
            graphics.drawString(font, "‹", listRight - 35, y + 177,
                    playerScroll > 0 ? TEXT_COLOR : 0xFF555555);
            graphics.drawString(font, "›", listRight - 15, y + 177,
                    playerScroll + 6 < players.size() ? TEXT_COLOR : 0xFF555555);
        }

        int formX = x + 190;
        graphics.drawString(font, "ПОЛУЧАТЕЛЬ", formX, listTop, MUTED_COLOR);
        String selectedName = selectedPlayerIndex >= 0 && selectedPlayerIndex < players.size()
                ? players.get(selectedPlayerIndex).name() : "Не выбран";
        graphics.drawString(font, font.plainSubstrByWidth(selectedName, right - formX - 16),
                formX, listTop + 17, TEXT_COLOR);
        graphics.drawString(font, "СУММА В АРКОНАХ", formX, y + 77, MUTED_COLOR);
        int inputTop = y + 92;
        drawBorder(graphics, formX, inputTop, right - 10, inputTop + 27,
                transferAmountFocused ? 0xFF73B7FF : 0xFFFFFFFF);
        String amountText = transferAmount.isEmpty() ? "Например, 125.50" : transferAmount;
        graphics.drawString(font, amountText, formX + 8, inputTop + 9,
                transferAmount.isEmpty() ? 0xFF777E88 : TEXT_COLOR);
        if (transferAmountFocused && (Util.getMillis() / 500L) % 2L == 0L) {
            int cursorX = formX + 8 + font.width(transferAmount);
            graphics.fill(cursorX, inputTop + 7, cursorX + 1, inputTop + 20, TEXT_COLOR);
        }

        int actionTop = y + 132;
        if (transferConfirm) {
            graphics.drawString(font, "Подтверди перевод:", formX, actionTop - 8, 0xFFFFC96B);
            graphics.drawString(font, transferAmount + " ✦ → " + selectedName,
                    formX, actionTop + 8, TEXT_COLOR);
            drawBorder(graphics, formX, actionTop + 29, formX + 118, actionTop + 50, 0xFF65D6A0);
            graphics.drawCenteredString(font, "Подтвердить", formX + 59, actionTop + 36, 0xFF65D6A0);
            drawBorder(graphics, formX + 126, actionTop + 29, formX + 205, actionTop + 50, 0xFF777E88);
            graphics.drawCenteredString(font, "Отмена", formX + 165, actionTop + 36, MUTED_COLOR);
        } else {
            drawBorder(graphics, formX, actionTop + 8, formX + 205, actionTop + 34, 0xFFFFFFFF);
            graphics.drawCenteredString(font, "Продолжить", formX + 102, actionTop + 17,
                    selectedPlayerIndex >= 0 && validTransferAmount() ? 0xFF73B7FF : 0xFF666666);
        }

        switch (EconomyClientState.transferStatus()) {
            case PENDING -> graphics.drawString(font, "Выполняем перевод...", formX, y + 195, MUTED_COLOR);
            case SUCCESS -> graphics.drawString(font, "Перевод выполнен: " +
                    EconomyClientState.transferRecipient(), formX, y + 195, 0xFF65D6A0);
            case ERROR -> graphics.drawString(font, transferErrorText(EconomyClientState.transferCode()),
                    formX, y + 195, 0xFFFF8585);
            default -> { }
        }
    }

    private boolean validTransferAmount() {
        if (transferAmount.isBlank()) return false;
        try {
            BigDecimal amount = new BigDecimal(transferAmount);
            return amount.signum() > 0 && amount.compareTo(new BigDecimal("999999999999999.9999")) <= 0
                    && amount.stripTrailingZeros().scale() <= EconomyClientState.decimalPlaces();
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private String transferErrorText(String code) {
        if (code == null) return "Перевод не выполнен.";
        return switch (code) {
            case "INSUFFICIENT_FUNDS" -> "Недостаточно средств.";
            case "SAME_ACCOUNT" -> "Нельзя перевести самому себе.";
            case "INVALID_AMOUNT", "invalid_amount" -> "Проверь сумму перевода.";
            case "RECIPIENT_OFFLINE" -> "Игрок больше не в сети.";
            case "RECIPIENT_NOT_FOUND" -> "Аккаунт получателя не найден.";
            default -> "Не удалось выполнить перевод.";
        };
    }


    private void renderBank(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int middle = (x + right) / 2;
        int cardBottom = y + 78;

        graphics.fill(x, y, middle - 5, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, middle - 5, cardBottom, 0xFFFFFFFF);
        graphics.fill(middle + 5, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, middle + 5, y, right, cardBottom, 0xFFFFFFFF);

        graphics.drawString(font, "ИГРОВОЙ КОШЕЛЁК", x + 12, y + 11, MUTED_COLOR);
        graphics.drawString(font, "БАНКОВСКИЙ СЧЁТ", middle + 17, y + 11, MUTED_COLOR);
        graphics.drawString(font, formatBankBalance(EconomyClientState.balance()),
                x + 12, y + 35, TEXT_COLOR);
        graphics.drawString(font, formatBankBalance(EconomyClientState.bankBalance()),
                middle + 17, y + 35, 0xFF73B7FF);
        graphics.drawString(font, EconomyClientState.currencySymbol() + "  "
                        + CurrencyFormatter.formatName(
                        EconomyClientState.bankBalance() == null ? BigDecimal.ZERO : EconomyClientState.bankBalance(),
                        EconomyClientState.currencyName()),
                middle + 17, y + 55, ACCENT_COLOR);

        int operationTop = y + 90;
        int operationBottom = Math.min(y + 211, bottom - 38);
        graphics.fill(x, operationTop, right, operationBottom, 0xFF050505);
        drawBorder(graphics, x, operationTop, right, operationBottom, 0xFFFFFFFF);
        graphics.drawString(font, "ОПЕРАЦИЯ СО СЧЁТОМ", x + 12, operationTop + 10, TEXT_COLOR);
        graphics.drawString(font, "СУММА В АРКОНАХ", x + 12, operationTop + 34, MUTED_COLOR);

        int inputTop = operationTop + 49;
        drawBorder(graphics, x + 12, inputTop, right - 12, inputTop + 27,
                bankAmountFocused ? 0xFF73B7FF : 0xFFFFFFFF);
        String input = bankAmount.isEmpty() ? "Введите сумму" : bankAmount;
        graphics.drawString(font, input, x + 21, inputTop + 9,
                bankAmount.isEmpty() ? 0xFF777E88 : TEXT_COLOR);
        if (bankAmountFocused && (Util.getMillis() / 500L) % 2L == 0L) {
            int cursorX = x + 21 + font.width(bankAmount);
            graphics.fill(cursorX, inputTop + 7, cursorX + 1, inputTop + 20, TEXT_COLOR);
        }

        int buttonTop = operationTop + 84;
        int buttonMiddle = (x + right) / 2;
        boolean pending = EconomyClientState.bankOperationStatus()
                == EconomyClientState.BankOperationStatus.PENDING;
        boolean actionable = !pending && validBankAmount();
        drawBorder(graphics, x + 12, buttonTop, buttonMiddle - 5, buttonTop + 25, 0xFF477E65);
        drawBorder(graphics, buttonMiddle + 5, buttonTop, right - 12, buttonTop + 25, 0xFF4B6E91);
        graphics.drawCenteredString(font, "Положить в банк",
                (x + 12 + buttonMiddle - 5) / 2, buttonTop + 8,
                actionable ? 0xFF65D6A0 : 0xFF555555);
        graphics.drawCenteredString(font, "Снять в кошелёк",
                (buttonMiddle + 5 + right - 12) / 2, buttonTop + 8,
                actionable ? 0xFF73B7FF : 0xFF555555);

        int statusY = buttonTop + 27;
        switch (EconomyClientState.bankStatus()) {
            case IDLE, LOADING -> graphics.drawString(font, "Загружаем банковский счёт...",
                    x + 12, statusY, MUTED_COLOR);
            case ERROR -> graphics.drawString(font, "Не удалось загрузить банковский счёт.",
                    x + 12, statusY, 0xFFFF8585);
            case READY -> {
                switch (EconomyClientState.bankOperationStatus()) {
                    case PENDING -> graphics.drawString(font, "Проводим операцию...",
                            x + 12, statusY, MUTED_COLOR);
                    case SUCCESS -> graphics.drawString(font, "Операция выполнена успешно.",
                            x + 12, statusY, 0xFF65D6A0);
                    case ERROR -> graphics.drawString(font, bankOperationErrorText(
                                    EconomyClientState.bankOperationCode()),
                            x + 12, statusY, 0xFFFF8585);
                    default -> { }
                }
            }
        }
    }

    private String formatBankBalance(BigDecimal value) {
        if (value == null) return EconomyClientState.bankStatus() == EconomyClientState.BankStatus.ERROR
                || EconomyClientState.status() == EconomyClientState.Status.ERROR
                ? "Недоступно" : "Загрузка...";
        String pattern = EconomyClientState.decimalPlaces() == 0
                ? "#,##0" : "#,##0." + "0".repeat(EconomyClientState.decimalPlaces());
        DecimalFormat format = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value) + " " + EconomyClientState.currencySymbol();
    }

    private boolean validBankAmount() {
        if (bankAmount.isBlank()) return false;
        try {
            BigDecimal amount = new BigDecimal(bankAmount);
            return amount.signum() > 0
                    && amount.compareTo(new BigDecimal("999999999999999.9999")) <= 0
                    && amount.stripTrailingZeros().scale() <= EconomyClientState.decimalPlaces();
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private String bankOperationErrorText(String code) {
        if (code == null) return "Не удалось выполнить операцию.";
        return switch (code) {
            case "INSUFFICIENT_FUNDS" -> "Недостаточно средств на выбранном счёте.";
            case "INVALID_AMOUNT", "invalid_amount" -> "Проверьте введённую сумму.";
            case "not_connected" -> "Нет соединения с сервером.";
            case "request_cooldown" -> "Подождите немного перед следующей операцией.";
            case "bank_unavailable" -> "Банковский счёт временно недоступен.";
            default -> "Банковская операция не выполнена.";
        };
    }

    private void renderMetro(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 16;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        EconomyClientState.MetroStatus status = EconomyClientState.metroStatus();
        if (status == EconomyClientState.MetroStatus.LOADING) {
            graphics.drawString(font, "ЗАГРУЗКА СХЕМЫ МЕТРО...", x + 12, y + 12, ACCENT_COLOR);
            return;
        }
        if (status == EconomyClientState.MetroStatus.ERROR) {
            graphics.drawString(font, "СХЕМА МЕТРО НЕДОСТУПНА", x + 12, y + 12, 0xFFFF7777);
            graphics.drawString(font, "Код ошибки: " + EconomyClientState.metroError(), x + 12, y + 32, MUTED_COLOR);
            return;
        }
        List<EconomyMessage.MetroLineEntry> lines = EconomyClientState.metroLines();
        List<EconomyMessage.MetroStationEntry> stations = EconomyClientState.metroStations();
        if (lines.isEmpty()) {
            graphics.drawString(font, "МЕТРО ЕЩЁ НЕ НАСТРОЕНО", x + 14, y + 20, ACCENT_COLOR);
            graphics.drawString(font, "Администратор может создать ветки командой /metro help.",
                    x + 14, y + 42, MUTED_COLOR);
            return;
        }

        graphics.drawString(font, "Перетаскивайте карту мышью, колесо — масштаб.",
                x + 12, y + 9, MUTED_COLOR);
        MetroMapRenderer.render(graphics, font, lines, stations,
                metroMapLeft(), metroMapTop(), metroMapRight(), metroMapBottom(),
                metroPanX, metroPanY, metroZoom);
    }

    private int metroMapLeft() { return left + SIDEBAR_WIDTH + 18 + 10; }
    private int metroMapTop() { return top + 65 + 46 + 28; }
    private int metroMapRight() { return left + panelWidth - 18 - 10; }
    private int metroMapBottom() { return top + panelHeight - 16 - 12; }


    private void renderCosmetics(GuiGraphics graphics, int x, int y, int right, int bottom,
                                 int mouseX, int mouseY) {
        boolean collectionOnly = activeSection == 8;
        int cardBottom = bottom - 16;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);

        if (EconomyClientState.cosmeticsStatus() == EconomyClientState.CosmeticsStatus.LOADING
                || EconomyClientState.cosmeticsStatus() == EconomyClientState.CosmeticsStatus.IDLE) {
            drawCenteredText(graphics, collectionOnly ? "ЗАГРУЖАЕМ КОЛЛЕКЦИЮ..." : "ЗАГРУЖАЕМ МАГАЗИН...",
                    (x + right) / 2, y + 100, ACCENT_COLOR);
            return;
        }
        if (EconomyClientState.cosmeticsStatus() == EconomyClientState.CosmeticsStatus.ERROR) {
            drawCenteredText(graphics, collectionOnly ? "КОЛЛЕКЦИЯ НЕДОСТУПНА" : "МАГАЗИН НЕДОСТУПЕН",
                    (x + right) / 2, y + 94, 0xFFFF8585);
            drawCenteredText(graphics, "Код: " + EconomyClientState.cosmeticActionCode(),
                    (x + right) / 2, y + 113, MUTED_COLOR);
            return;
        }

        String[] filters = {"ВСЕ", "ОБЫЧНЫЕ", "РЕДКИЕ", "ЭПИЧЕСКИЕ", "ЛЕГЕНДАРНЫЕ"};
        int tabY = y + 5;
        int tabGap = 3;
        int tabWidth = (right - x - 16 - tabGap * 4) / 5;
        for (int i = 0; i < filters.length; i++) {
            int tabX = x + 8 + i * (tabWidth + tabGap);
            int color = i == cosmeticRarityFilter ? rarityColorForFilter(i) : 0xFF555B65;
            drawBorder(graphics, tabX, tabY, tabX + tabWidth, tabY + 22, color);
            graphics.drawCenteredString(font, filters[i], tabX + tabWidth / 2, tabY + 7,
                    i == cosmeticRarityFilter ? color : MUTED_COLOR);
        }

        List<EconomyMessage.CosmeticEntry> filtered = EconomyClientState.cosmetics().stream()
                .filter(item -> !collectionOnly || EconomyClientState.ownedCosmetics().contains(item.id()))
                .filter(item -> cosmeticRarityFilter == 0
                        || item.rarity().equals(rarityName(cosmeticRarityFilter)))
                .toList();

        int gridX = x + 8;
        int gridY = y + 32;
        int gridRight = right - 8;
        int gapX = 8;
        int gapY = 7;
        int cardWidth = (gridRight - gridX - gapX) / 2;
        int cardHeight = 100;
        int visibleRows = 2;
        int totalRows = (filtered.size() + 1) / 2;
        cosmeticScroll = Math.max(0, Math.min(cosmeticScroll, Math.max(0, totalRows - visibleRows)));

        if (filtered.isEmpty()) {
            drawCenteredText(graphics, collectionOnly ? "КОЛЛЕКЦИЯ ПОКА ПУСТА"
                    : "В ЭТОЙ КАТЕГОРИИ ПОКА НЕТ АКСЕССУАРОВ",
                    (x + right) / 2, gridY + 78, MUTED_COLOR);
        } else {
            for (int row = 0; row < visibleRows; row++) {
                for (int column = 0; column < 2; column++) {
                    int index = (cosmeticScroll + row) * 2 + column;
                    if (index >= filtered.size()) continue;
                    EconomyMessage.CosmeticEntry item = filtered.get(index);
                    int cardX = gridX + column * (cardWidth + gapX);
                    int cardY = gridY + row * (cardHeight + gapY);
                    boolean selected = item.id().equals(selectedCosmeticId);
                    boolean owned = EconomyClientState.ownedCosmetics().contains(item.id());
                    boolean equipped = item.id().equals(EconomyClientState.equippedCosmetic());
                    boolean pending = "PENDING".equals(EconomyClientState.cosmeticActionCode());
                    int rarity = rarityColor(item.rarity());

                    drawBorder(graphics, cardX, cardY, cardX + cardWidth, cardY + cardHeight,
                            selected ? rarity : 0xFFFFFFFF);
                    graphics.fill(cardX + 2, cardY + 5, cardX + 4, cardY + cardHeight - 5, rarity);
                    graphics.fill(cardX + 5, cardY + 5, cardX + cardWidth - 5, cardY + 6, 0xFF383838);

                    graphics.renderItem(cosmeticIcon(item.id()), cardX + 9, cardY + 10);
                    int textX = cardX + 34;
                    int textWidth = Math.max(64, cardWidth - 44);
                    graphics.drawString(font, font.plainSubstrByWidth(item.name(), textWidth),
                            textX, cardY + 8, selected ? TEXT_COLOR : 0xFFE0E0E0);
                    String meta = rarityLabel(item.rarity()) + " · " + typeLabel(item.type());
                    graphics.drawString(font, font.plainSubstrByWidth(meta, textWidth),
                            textX, cardY + 24, rarity);
                    drawWrappedText(graphics, item.description(), cardX + 9, cardY + 43,
                            cardWidth - 18, 11, 2, MUTED_COLOR);

                    String price = owned ? (equipped ? "НАДЕТО" : "КУПЛЕНО")
                            : item.price() + " " + EconomyClientState.currencySymbol();
                    graphics.drawString(font, font.plainSubstrByWidth(price, Math.max(48, cardWidth - 88)),
                            cardX + 9, cardY + 83, owned ? 0xFF65D6A0 : 0xFFFFD166);

                    int actionLeft = cardX + cardWidth - 76;
                    int actionTop = cardY + 77;
                    int actionColor = pending ? 0xFF555555 : equipped ? 0xFF65D6A0
                            : owned ? 0xFF73B7FF : 0xFFFFD166;
                    drawBorder(graphics, actionLeft, actionTop, cardX + cardWidth - 7,
                            actionTop + 19, actionColor);
                    String actionLabel = pending ? "..." : equipped ? "СНЯТЬ" : owned ? "НАДЕТЬ" : "КУПИТЬ";
                    Component pixelLabel = Component.literal(actionLabel)
                            .withStyle(Style.EMPTY.withFont(ResourceLocation.withDefaultNamespace("default")));
                    graphics.drawCenteredString(font, pixelLabel,
                            (actionLeft + cardX + cardWidth - 7) / 2,
                            actionTop + 6, pending ? MUTED_COLOR : TEXT_COLOR);
                }
            }
        }

        String action = EconomyClientState.cosmeticActionCode();
        if (action != null && !"PENDING".equals(action)) {
            String message = switch (action) {
                case "PURCHASED" -> "Покупка успешна!";
                case "EQUIPPED" -> "Аксессуар надет.";
                case "UNEQUIPPED" -> "Аксессуар снят.";
                case "ALREADY_OWNED" -> "У вас уже есть этот аксессуар.";
                case "INSUFFICIENT_FUNDS" -> "Недостаточно Арконов.";
                case "NOT_OWNED" -> "Сначала приобретите аксессуар.";
                case "REFUND_FAILED" -> "Ошибка возврата! Обратитесь к администрации.";
                default -> "Операция не выполнена: " + action;
            };
            drawText(graphics, message, x + 10, cardBottom - 13,
                    action.equals("PURCHASED") || action.equals("EQUIPPED")
                            || action.equals("UNEQUIPPED") ? 0xFF65D6A0 : 0xFFFF8585);
        }
    }

    private ItemStack cosmeticIcon(String id) {
        if (id.contains("cherry")) return new ItemStack(Items.CHERRY_SAPLING);
        if (id.contains("moon") || id.contains("halo")) return new ItemStack(Items.AMETHYST_SHARD);
        if (id.contains("mint")) return new ItemStack(Items.GLOW_INK_SAC);
        if (id.contains("electric")) return new ItemStack(Items.LIGHTNING_ROD);
        if (id.contains("golden")) return new ItemStack(Items.GOLD_NUGGET);
        if (id.contains("rune")) return new ItemStack(Items.ENCHANTED_BOOK);
        if (id.contains("ice")) return new ItemStack(Items.PACKED_ICE);
        if (id.contains("ember")) return new ItemStack(Items.COAL);
        if (id.contains("star")) return new ItemStack(Items.NETHER_STAR);
        if (id.contains("phoenix")) return new ItemStack(Items.FIRE_CHARGE);
        return new ItemStack(Items.PRISMARINE_CRYSTALS);
    }

    private void drawWrappedText(GuiGraphics graphics, String value, int x, int y,
                                 int maxWidth, int lineHeight, int maxLines, int color) {
        if (value == null || value.isBlank()) return;
        StringBuilder line = new StringBuilder();
        int renderedLines = 0;
        for (String word : value.trim().split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.width(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
            } else {
                if (!line.isEmpty()) {
                    graphics.drawString(font, line.toString(), x, y + renderedLines * lineHeight, color);
                    renderedLines++;
                    if (renderedLines >= maxLines) return;
                }
                line.setLength(0);
                line.append(word);
            }
        }
        if (!line.isEmpty() && renderedLines < maxLines)
            graphics.drawString(font, line.toString(), x, y + renderedLines * lineHeight, color);
    }

    private EconomyMessage.CosmeticEntry selectedCosmetic() {
        return EconomyClientState.cosmetics().stream()
                .filter(item -> item.id().equals(selectedCosmeticId)).findFirst().orElse(null);
    }

    private int rarityColorForFilter(int filter) {
        return switch (filter) {
            case 1 -> 0xFF9A9FA8;
            case 2 -> 0xFF4F9DFF;
            case 3 -> 0xFFB879FF;
            case 4 -> 0xFFFFB23E;
            default -> ACCENT_COLOR;
        };
    }

    private int rarityColor(String rarity) {
        return switch (rarity) {
            case "RARE" -> 0xFF4F9DFF;
            case "EPIC" -> 0xFFB879FF;
            case "LEGENDARY" -> 0xFFFFB23E;
            default -> 0xFF9A9FA8;
        };
    }

    private String rarityName(int filter) {
        return switch (filter) {
            case 1 -> "COMMON";
            case 2 -> "RARE";
            case 3 -> "EPIC";
            case 4 -> "LEGENDARY";
            default -> "";
        };
    }

    private String rarityLabel(String rarity) {
        return switch (rarity) {
            case "RARE" -> "РЕДКИЙ";
            case "EPIC" -> "ЭПИЧЕСКИЙ";
            case "LEGENDARY" -> "ЛЕГЕНДАРНЫЙ";
            default -> "ОБЫЧНЫЙ";
        };
    }

    private String typeLabel(String type) {
        return switch (type) {
            case "SPIRAL" -> "СПИРАЛЬ";
            case "AURA" -> "АУРА";
            default -> "ЧАСТИЦЫ";
        };
    }

    private void renderRestrictedOffers(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 16;
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        graphics.drawString(font, "ЭКСКЛЮЗИВНЫЕ ВЫПУСКИ", x + 12, y + 8, 0xFFFFD166);

        switch (EconomyClientState.restrictedOffersStatus()) {
            case IDLE, LOADING -> {
                drawCenteredText(graphics, "ЗАГРУЖАЕМ ПРЕДЛОЖЕНИЯ...", (x + right) / 2, y + 96, MUTED_COLOR);
                return;
            }
            case ERROR -> {
                drawCenteredText(graphics, "ПРЕДЛОЖЕНИЯ НЕДОСТУПНЫ", (x + right) / 2, y + 92, 0xFFFF8585);
                drawCenteredText(graphics, EconomyClientState.restrictedOfferPurchaseStatus() == null
                        ? "Проверьте соединение с сервером."
                        : EconomyClientState.restrictedOfferPurchaseStatus(), (x + right) / 2, y + 110, MUTED_COLOR);
                return;
            }
            case READY -> { }
        }

        List<EconomyMessage.RestrictedOfferEntry> offers = EconomyClientState.restrictedOffers();
        if (offers.isEmpty()) {
            drawCenteredText(graphics, "ПОКА НЕТ ОГРАНИЧЕННЫХ ПРЕДЛОЖЕНИЙ",
                    (x + right) / 2, y + 96, MUTED_COLOR);
            return;
        }

        int visible = Math.min(3, offers.size());
        restrictedOfferScroll = Math.max(0, Math.min(restrictedOfferScroll, Math.max(0, offers.size() - visible)));
        for (int row = 0; row < visible; row++) {
            EconomyMessage.RestrictedOfferEntry offer = offers.get(restrictedOfferScroll + row);
            int cardY = y + 27 + row * 62;
            int cardRight = right - 8;
            graphics.fill(x + 5, cardY, cardRight, cardY + 56, 0xFF080808);
            drawBorder(graphics, x + 5, cardY, cardRight, cardY + 56, 0xFF777777);
            int rarityColor = switch (offer.rarity()) {
                case "RARE" -> 0xFF73B7FF;
                case "EPIC" -> 0xFFB99AFF;
                case "LEGENDARY" -> 0xFFFFD166;
                default -> 0xFFB0B5BE;
            };
            graphics.renderItem(cosmeticIcon(offer.cosmeticId()), x + 10, cardY + 10);
            graphics.drawString(font, trimContractText(offer.title(), 27),
                    x + 34, cardY + 6, TEXT_COLOR);
            graphics.drawString(font, trimContractText(offer.description(), 38),
                    x + 34, cardY + 21, MUTED_COLOR);
            int remaining = Math.max(0, offer.totalSupply() - offer.soldCount());
            String stock = rarityLabel(offer.rarity()) + " · ОСТАЛОСЬ " + remaining + "/" + offer.totalSupply();
            graphics.drawString(font, trimContractText(stock, 34), x + 34, cardY + 39, rarityColor);

            int buttonX = right - 112;
            boolean owned = offer.cosmeticOwned();
            boolean active = "ACTIVE".equals(offer.status()) && remaining > 0 && !owned;
            String label = offer.ownedSerialNumber() != null ? "КУПЛЕНО #" + offer.ownedSerialNumber()
                    : owned ? "УЖЕ ЕСТЬ"
                    : remaining == 0 || "SOLD_OUT".equals(offer.status()) ? "РАСПРОДАНО"
                    : "ACTIVE".equals(offer.status()) ? "КУПИТЬ"
                    : "НЕДОСТУПНО";
            graphics.drawString(font, offer.price() + " " + EconomyClientState.currencySymbol(),
                    buttonX + 3, cardY + 7, 0xFFFFD166);
            drawContractButton(graphics, buttonX, cardY + 29, 98, 21, label, active,
                    0, 0, active ? 0xFFFFD166 : MUTED_COLOR);
        }

        if (offers.size() > visible) {
            graphics.drawString(font, "ПРЕДЛОЖЕНИЕ " + (restrictedOfferScroll + 1) + "–"
                    + (restrictedOfferScroll + visible) + " ИЗ " + offers.size()
                    + " · КОЛЕСО МЫШИ ДЛЯ ПРОКРУТКИ", x + 12, cardBottom - 13, MUTED_COLOR);
        }
        String result = EconomyClientState.restrictedOfferPurchaseStatus();
        if (result != null && !"SUCCESS".equals(result) && !"PENDING".equals(result)
                && EconomyClientState.restrictedOffersStatus() == EconomyClientState.RestrictedOffersStatus.READY) {
            String message = switch (result) {
                case "INSUFFICIENT_FUNDS" -> "Недостаточно Арконов.";
                case "ALREADY_OWNED" -> "Этот аксессуар уже есть в коллекции.";
                case "SOLD_OUT" -> "Тираж закончился.";
                case "UNAVAILABLE" -> "Предложение временно недоступно.";
                case "NOT_FOUND" -> "Предложение не найдено.";
                case "request_cooldown" -> "Подождите немного и повторите попытку.";
                default -> "Не удалось выполнить покупку.";
            };
            graphics.drawString(font, message, x + 12, cardBottom - 26, 0xFFFF8585);
        } else if ("SUCCESS".equals(result)) {
            graphics.drawString(font, "ПОКУПКА УСПЕШНА · ЭКЗЕМПЛЯР №"
                    + EconomyClientState.restrictedOfferSerial(), x + 12, cardBottom - 26, 0xFF65D6A0);
        } else if ("PENDING".equals(result)) {
            graphics.drawString(font, "ОБРАБАТЫВАЕМ ПОКУПКУ...", x + 12, cardBottom - 26, MUTED_COLOR);
        }
    }

    private void renderSectionPlaceholder(
            GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = Math.min(y + 112, bottom - 38);
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFFFFFFFF);
        graphics.drawString(font, "НЕДВИЖИМОСТЬ",
                x + 14, y + 18, ACCENT_COLOR);
        graphics.drawString(font, "РАЗДЕЛ СКОРО ОТКРОЕТСЯ",
                x + 14, y + 42, TEXT_COLOR);
        graphics.drawString(font, "Покупка, владение и доход от объектов города.",
                x + 14, y + 67, MUTED_COLOR);
    }


    private void renderContracts(GuiGraphics graphics, int x, int y, int right, int bottom, int mouseX, int mouseY) {
        int width = right - x;
        if (contractCreateMode) {
            graphics.drawString(font, "НОВАЯ ЗАЯВКА", x + 8, y + 3, ACCENT_COLOR);
            graphics.drawString(font, "НАГРАДА БУДЕТ ЗАРЕЗЕРВИРОВАНА ДО ПОДТВЕРЖДЕНИЯ РАБОТЫ",
                    x + 8, y + 18, MUTED_COLOR);
            drawContractInput(graphics, x + 8, y + 40, width - 16, 23, "Название работы", contractTitle, contractInputFocus == 0);
            drawContractInput(graphics, x + 8, y + 75, width - 16, 36, "Описание и место выполнения", contractDescription, contractInputFocus == 1);
            drawContractInput(graphics, x + 8, y + 124, 160, 23, "Оплата в Арконах", contractReward, contractInputFocus == 2);
            drawContractButton(graphics, x + 8, y + 166, 132, 25, "ОПУБЛИКОВАТЬ", true,
                    mouseX, mouseY, 0xFF65D6A0);
            drawContractButton(graphics, x + 150, y + 166, 90, 25, "ОТМЕНА", true,
                    mouseX, mouseY, TEXT_COLOR);
            if (EconomyClientState.contractOperationCode() != null
                    && !"PENDING".equals(EconomyClientState.contractOperationCode())) {
                graphics.drawString(font, contractStatusText(EconomyClientState.contractOperationCode()),
                        x + 252, y + 174, 0xFFFF8585);
            } else if ("PENDING".equals(EconomyClientState.contractOperationCode())) {
                graphics.drawString(font, "ПУБЛИКАЦИЯ...", x + 252, y + 174, MUTED_COLOR);
            }
            return;
        }

        String[] tabs = {"ДОСТУПНЫЕ", "МОИ ЗАЯВКИ", "МОЯ РАБОТА"};
        int[] tabX = {x + 4, x + 100, x + 220};
        int[] tabW = {88, 112, 100};
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = contractFilter == i;
            drawContractButton(graphics, tabX[i], y + 1, tabW[i], 22, tabs[i], selected,
                    mouseX, mouseY, selected ? SECTION_COLORS[3] : TEXT_COLOR);
        }
        drawContractButton(graphics, right - 112, y + 1, 104, 22, "+ СОЗДАТЬ", true,
                mouseX, mouseY, SECTION_COLORS[0]);

        if (EconomyClientState.contractsStatus() == EconomyClientState.ContractsStatus.LOADING) {
            graphics.drawCenteredString(font, "ЗАГРУЗКА ЗАЯВОК...", (x + right) / 2, y + 100, MUTED_COLOR);
            return;
        }
        if (EconomyClientState.contractsStatus() == EconomyClientState.ContractsStatus.ERROR) {
            graphics.drawCenteredString(font, "НЕ УДАЛОСЬ ЗАГРУЗИТЬ ЗАЯВКИ", (x + right) / 2, y + 100, 0xFFFF8585);
            return;
        }
        List<EconomyMessage.ContractEntry> contracts = EconomyClientState.contracts();
        if (contracts.isEmpty()) {
            graphics.drawCenteredString(font, contractFilter == 0 ? "ПОКА НЕТ ДОСТУПНЫХ ЗАЯВОК"
                    : "ЗДЕСЬ ПОКА ПУСТО", (x + right) / 2, y + 92, MUTED_COLOR);
            return;
        }
        int rowY = y + 31;
        for (int i = 0; i < contracts.size() && i < 3; i++) {
            EconomyMessage.ContractEntry contract = contracts.get(i);
            int cardY = rowY + i * 62;
            graphics.fill(x + 4, cardY, right - 4, cardY + 56, 0xFF050505);
            drawBorder(graphics, x + 4, cardY, right - 4, cardY + 56, 0xFFFFFFFF);
            graphics.drawString(font, trimContractText(contract.title(), 33), x + 14, cardY + 7, TEXT_COLOR);
            graphics.drawString(font, trimContractText(contract.description(), 42), x + 14, cardY + 22, MUTED_COLOR);
            String ownerLine = "ЗАКАЗЧИК: " + contract.creatorName();
            if (contractFilter == 1) ownerLine = "ИСПОЛНИТЕЛЬ: " + (contract.workerName() == null ? "не назначен" : contract.workerName());
            graphics.drawString(font, trimContractText(ownerLine, 34), x + 14, cardY + 38, MUTED_COLOR);
            graphics.drawString(font, contract.reward() + " ✦", right - 110, cardY + 8, SECTION_COLORS[0]);
            String action = contractActionLabel(contract);
            if (!action.isEmpty()) {
                int buttonX = right - 112;
                drawContractButton(graphics, buttonX, cardY + 29, 98, 21, action, true,
                        mouseX, mouseY, SECTION_COLORS[3]);
            } else {
                graphics.drawString(font, contractStatusLabel(contract.status()), right - 110, cardY + 35, MUTED_COLOR);
            }
        }
        String op = EconomyClientState.contractOperationCode();
        if (op != null && !"SUCCESS".equals(op) && !"PENDING".equals(op)) {
            graphics.drawString(font, contractStatusText(op), x + 8, bottom - 28, 0xFFFF8585);
        }
    }

    private void drawContractInput(GuiGraphics graphics, int x, int y, int width, int height,
                                   String placeholder, String value, boolean focused) {
        graphics.fill(x, y, x + width, y + height, 0xFF050505);
        drawBorder(graphics, x, y, x + width, y + height, focused ? SECTION_COLORS[3] : 0xFFFFFFFF);
        String shown = value.isEmpty() ? placeholder : value;
        graphics.drawString(font, trimContractText(shown, Math.max(8, (width - 16) / 6)),
                x + 8, y + (height - 8) / 2, value.isEmpty() ? MUTED_COLOR : TEXT_COLOR);
    }

    private void drawContractButton(GuiGraphics graphics, int x, int y, int width, int height,
                                    String label, boolean enabled, int mouseX, int mouseY, int accent) {
        boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        drawBorder(graphics, x, y, x + width, y + height, 0xFFFFFFFF);
        graphics.drawCenteredString(font, label, x + width / 2, y + (height - 8) / 2,
                enabled && hovered ? accent : (enabled ? TEXT_COLOR : MUTED_COLOR));
    }

    private String contractActionLabel(EconomyMessage.ContractEntry contract) {
        return switch (contractFilter) {
            case 0 -> "OPEN".equals(contract.status()) ? "ВЗЯТЬ" : "";
            case 1 -> "OPEN".equals(contract.status()) ? "ОТМЕНИТЬ"
                    : "SUBMITTED".equals(contract.status()) ? "ПОДТВЕРДИТЬ" : "";
            case 2 -> "ACCEPTED".equals(contract.status()) ? "СДАТЬ РАБОТУ" : "";
            default -> "";
        };
    }

    private String contractStatusLabel(String status) {
        return switch (status) {
            case "ACCEPTED" -> "В РАБОТЕ";
            case "SUBMITTED" -> "НА ПРОВЕРКЕ";
            case "COMPLETED" -> "ЗАВЕРШЕНО";
            case "CANCELLED" -> "ОТМЕНЕНО";
            default -> status;
        };
    }

    private String contractStatusText(String status) {
        return switch (status) {
            case "INSUFFICIENT_FUNDS" -> "Недостаточно Арконов.";
            case "INVALID_AMOUNT" -> "Проверь сумму награды.";
            case "SELF_ACCEPT" -> "Нельзя принять собственную заявку.";
            case "INVALID_STATUS" -> "Статус заявки уже изменился.";
            case "NOT_OWNER" -> "Подтвердить может только заказчик.";
            case "NOT_WORKER" -> "Это не ваша работа.";
            case "BALANCE_LIMIT" -> "Баланс получателя достиг лимита.";
            case "NOT_FOUND" -> "Заявка не найдена.";
            case "FAILED" -> "Не удалось выполнить операцию.";
            default -> "Операция: " + status;
        };
    }

    private String trimContractText(String value, int maxChars) {
        if (value == null) return "";
        return value.length() <= maxChars ? value : value.substring(0, Math.max(0, maxChars - 1)) + "…";
    }

    private void drawReadableString(GuiGraphics graphics, String value, int x, int y, int color) {
        drawReadableString(graphics, Component.literal(value), x, y, color);
    }

    private void drawReadableString(GuiGraphics graphics, Component value, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(1.12F, 1.12F, 1.0F);
        graphics.drawString(font, value, 0, 0, color);
        graphics.pose().popPose();
    }

    private void drawReadableCenteredString(GuiGraphics graphics, String value, int centerX, int y, int color) {
        drawReadableCenteredString(graphics, Component.literal(value), centerX, y, color);
    }

    private void drawReadableCenteredString(GuiGraphics graphics, Component value, int centerX, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, y, 0.0F);
        graphics.pose().scale(1.12F, 1.12F, 1.0F);
        graphics.drawCenteredString(font, value, 0, 0, color);
        graphics.pose().popPose();
    }

    private Component styledText(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withFont(UI_FONT));
    }

    private void drawText(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.drawString(font, styledText(text), x, y, color);
    }

    private void drawCenteredText(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.drawCenteredString(font, styledText(text), x, y, color);
    }

    private float getLayoutScale() {
        float availableWidth = Math.max(1.0F, width - 32.0F);
        float availableHeight = Math.max(1.0F, height - 32.0F);
        float fitScale = Math.min(availableWidth / panelWidth, availableHeight / panelHeight);
        return Math.max(0.1F, Math.min(COMPACT_LAYOUT_SCALE, fitScale));
    }

    private void drawHeaderControl(GuiGraphics graphics, int mouseX, int mouseY,
                                   int x, int y, String label, boolean refresh) {
        int controlSize = refresh ? 28 : 24;
        boolean hovered = mouseX >= x && mouseX < x + controlSize
                && mouseY >= y && mouseY < y + controlSize;
        int accent = refresh ? 0xFF65D6A0 : 0xFFFF8585;
        graphics.pose().pushPose();
        float center = controlSize / 2.0F;
        graphics.pose().translate(x + center, y + center, 0.0F);
        float glyphScale = refresh ? 1.85F : 1.35F;
        graphics.pose().scale(glyphScale, glyphScale, 1.0F);
        graphics.drawCenteredString(font, label, 0, -4,
                hovered ? accent : TEXT_COLOR);
        graphics.pose().popPose();
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int lerpColor(int from, int to, float amount) {
        float t = Math.max(0.0F, Math.min(1.0F, amount));
        int a = (int) (((from >>> 24) & 255) + ((((to >>> 24) & 255) - ((from >>> 24) & 255)) * t));
        int r = (int) (((from >>> 16) & 255) + ((((to >>> 16) & 255) - ((from >>> 16) & 255)) * t));
        int g = (int) (((from >>> 8) & 255) + ((((to >>> 8) & 255) - ((from >>> 8) & 255)) * t));
        int b = (int) ((from & 255) + (((to & 255) - (from & 255)) * t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * Scanline rounded rectangle with fractional edge coverage for smooth curves.
     */
    /**
     * Rounded rectangles are rendered with a solid center and only the corner
     * scanlines. The previous implementation iterated over every pixel row,
     * creating hundreds of fill calls per frame for a static panel.
     */
    private static void drawRoundedRect(GuiGraphics graphics, int left, int top,
                                        int right, int bottom, int radius, int color) {
        int safeRadius = Math.max(0, Math.min(radius,
                Math.min((right - left) / 2, (bottom - top) / 2)));
        if (safeRadius == 0) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        if (bottom - top > safeRadius * 2) {
            graphics.fill(left, top + safeRadius, right, bottom - safeRadius, color);
        }
        for (int i = 0; i < safeRadius; i++) {
            double topDistance = safeRadius - (i + 0.5D);
            double inset = safeRadius - Math.sqrt(Math.max(0.0D,
                    safeRadius * safeRadius - topDistance * topDistance));
            drawAntialiasedScanline(graphics, left + inset, right - inset, top + i, color);
            drawAntialiasedScanline(graphics, left + inset, right - inset, bottom - 1 - i, color);
        }
    }

    private static void drawTopRoundedSection(GuiGraphics graphics, int left, int top,
                                               int right, int bottom, int radius, int color) {
        int safeRadius = Math.max(0, Math.min(radius,
                Math.min((right - left) / 2, bottom - top)));
        if (bottom - top > safeRadius) {
            graphics.fill(left, top + safeRadius, right, bottom, color);
        }
        for (int i = 0; i < safeRadius; i++) {
            double distance = safeRadius - (i + 0.5D);
            double inset = safeRadius - Math.sqrt(Math.max(0.0D,
                    safeRadius * safeRadius - distance * distance));
            drawAntialiasedScanline(graphics, left + inset, right - inset, top + i, color);
        }
    }

    private static void drawBottomRoundedSection(GuiGraphics graphics, int left, int top,
                                                  int right, int bottom, int radius, int color) {
        int safeRadius = Math.max(0, Math.min(radius,
                Math.min((right - left) / 2, bottom - top)));
        if (bottom - top > safeRadius) {
            graphics.fill(left, top, right, bottom - safeRadius, color);
        }
        for (int i = 0; i < safeRadius; i++) {
            double distance = i + 0.5D;
            double inset = safeRadius - Math.sqrt(Math.max(0.0D,
                    safeRadius * safeRadius - distance * distance));
            drawAntialiasedScanline(graphics, left + inset, right, bottom - safeRadius + i, color);
        }
    }

    private static void drawAntialiasedScanline(GuiGraphics graphics, double leftEdge,
                                                 double rightEdge, int y, int color) {
        int firstFull = (int) Math.ceil(leftEdge);
        int lastFull = (int) Math.floor(rightEdge);
        if (firstFull < lastFull) {
            graphics.fill(firstFull, y, lastFull, y + 1, color);
        }
        int leftPixel = (int) Math.floor(leftEdge);
        float leftCoverage = (float) (leftPixel + 1.0D - leftEdge);
        if (leftCoverage > 0.0F) {
            graphics.fill(leftPixel, y, leftPixel + 1, y + 1,
                    withAlpha(color, Math.round(((color >>> 24) & 255) * leftCoverage)));
        }
        int rightPixel = (int) Math.floor(rightEdge);
        float rightCoverage = (float) (rightEdge - rightPixel);
        if (rightCoverage > 0.0F && rightPixel != leftPixel) {
            graphics.fill(rightPixel, y, rightPixel + 1, y + 1,
                    withAlpha(color, Math.round(((color >>> 24) & 255) * rightCoverage)));
        }
    }

    private static void drawBorder(GuiGraphics graphics, int left, int top,
                                   int right, int bottom, int color) {
        drawRoundedRect(graphics, left, top, right, bottom, 10, color);
        drawRoundedRect(graphics, left + OUTLINE_THICKNESS, top + OUTLINE_THICKNESS,
                right - OUTLINE_THICKNESS, bottom - OUTLINE_THICKNESS, 9, PANEL_COLOR);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing || getAnimationProgress() < 0.999F) {
            return true;
        }
        if (button == 0) {
            float scale = getLayoutScale() * (0.001F + 0.999F * getAnimationProgress());
            mouseX = width / 2.0 + (mouseX - width / 2.0) / scale;
            mouseY = height / 2.0 + (mouseY - height / 2.0) / scale;
            int right = left + panelWidth;
            if (mouseY >= top + 7 && mouseY < top + 35) {
                if (mouseX >= right - 70 && mouseX < right - 42) {
                    if (activeSection == 5) EconomyClientNetwork.requestMetro();
                    else if (activeSection == 6) EconomyClientNetwork.requestHistory(EconomyClientState.historyPage());
                    else if (activeSection == 1) EconomyClientNetwork.requestPlayers();
                    else if (activeSection == 2) EconomyClientNetwork.requestBankBalance();
                    else if (activeSection == 3) EconomyClientNetwork.requestContracts(contractFilter);
                    else if (activeSection == 7 || activeSection == 8) EconomyClientNetwork.requestCosmetics();
                    else if (activeSection == 9) EconomyClientNetwork.requestRestrictedOffers();
                    else EconomyClientNetwork.requestBalance();
                    return true;
                }
                if (mouseX >= right - 36 && mouseX < right - 12) {
                    onClose();
                    return true;
                }
            }


            if (activeSection == 5 && mouseX >= metroMapLeft() && mouseX < metroMapRight()
                    && mouseY >= metroMapTop() && mouseY < metroMapBottom()) {
                metroDragging = true;
                return true;
            }

            int navX = left + 10;
            int navY = top + 53;
            int navWidth = SIDEBAR_WIDTH - 20;
            if (mouseX >= navX && mouseX < navX + navWidth
                    && mouseY >= navY && mouseY < navY + SECTIONS.size() * NAV_ROW_HEIGHT) {
                int index = (int) ((mouseY - navY) / NAV_ROW_HEIGHT);
                if (index >= 0 && index < SECTIONS.size()
                        && mouseY < navY + index * NAV_ROW_HEIGHT + NAV_ROW_HEIGHT - 3) {
                    if (activeSection == 2 && index != 2) bankAmountFocused = false;
                    activeSection = index;
                    if (activeSection == 5) EconomyClientNetwork.requestMetro();
                    if (activeSection == 6) EconomyClientNetwork.requestHistory(0);
                    if (activeSection == 7 || activeSection == 8) EconomyClientNetwork.requestCosmetics();
                    if (activeSection == 9) {
                        restrictedOfferScroll = 0;
                        EconomyClientNetwork.requestRestrictedOffers();
                    }
                    if (activeSection == 3) { contractFilter = 0; contractCreateMode = false; contractInputFocus = -1; EconomyClientNetwork.requestContracts(0); }
                    if (activeSection == 2) {
                        bankAmount = "";
                        bankAmountFocused = false;
                        EconomyClientNetwork.requestBankBalance();
                    }
                    if (activeSection == 1) {
                        EconomyClientNetwork.requestPlayers();
                        selectedPlayerIndex = -1;
                        playerScroll = 0;
                        transferConfirm = false;
                        transferAmountFocused = false;
                    }
                    if (activeSection != 3) contractInputFocus = -1;
                    if (activeSection == 0) {
                        transferAmountFocused = false;
                        bankAmountFocused = false;
                    }
                    return true;
                }
            }

            if (activeSection == 0) {
                int overviewX = left + SIDEBAR_WIDTH + 18;
                int overviewY = top + 65 + 46;
                int shortcutY = overviewY + 116;
                int shortcutBottom = overviewY + 190;
                int shortcutGap = 9;
                int shortcutWidth = (right - 18 - overviewX - shortcutGap * 2) / 3;
                if (mouseY >= shortcutY && mouseY < shortcutBottom) {
                    for (int i = 0; i < 3; i++) {
                        int cardX = overviewX + i * (shortcutWidth + shortcutGap);
                        if (mouseX >= cardX && mouseX < cardX + shortcutWidth) {
                            activeSection = switch (i) {
                                case 0 -> 1;
                                case 1 -> 2;
                                default -> 6;
                            };
                            if (activeSection == 1) {
                                EconomyClientNetwork.requestPlayers();
                                selectedPlayerIndex = -1;
                                playerScroll = 0;
                                transferConfirm = false;
                            } else if (activeSection == 2) {
                                EconomyClientNetwork.requestBankBalance();
                            } else {
                                EconomyClientNetwork.requestHistory(0);
                            }
                            return true;
                        }
                    }
                }
            }

            if (activeSection == 2) {
                int bankX = left + SIDEBAR_WIDTH + 18;
                int bankY = top + 65 + 46;
                int bankRight = right - 18;
                int operationTop = bankY + 90;
                int inputTop = operationTop + 49;
                if (mouseX >= bankX + 12 && mouseX < bankRight - 12
                        && mouseY >= inputTop && mouseY < inputTop + 27) {
                    bankAmountFocused = true;
                    return true;
                }
                bankAmountFocused = false;
                int buttonTop = operationTop + 84;
                int buttonMiddle = (bankX + bankRight) / 2;
                boolean pending = EconomyClientState.bankOperationStatus()
                        == EconomyClientState.BankOperationStatus.PENDING;
                if (!pending && validBankAmount()
                        && mouseY >= buttonTop && mouseY < buttonTop + 25) {
                    if (mouseX >= bankX + 12 && mouseX < buttonMiddle - 5) {
                        EconomyClientNetwork.bankOperation(true, bankAmount);
                        return true;
                    }
                    if (mouseX >= buttonMiddle + 5 && mouseX < bankRight - 12) {
                        EconomyClientNetwork.bankOperation(false, bankAmount);
                        return true;
                    }
                }
                return true;
            }

            if (activeSection == 1) {
                int tx = left + SIDEBAR_WIDTH + 18;
                int ty = top + 65 + 46;
                int listLeft = tx + 10;
                int listRight = tx + 174;
                int listTop = ty + 31;
                List<EconomyMessage.PlayerEntry> players = EconomyClientState.onlinePlayers();
                if (mouseX >= listLeft && mouseX < listRight
                        && mouseY >= listTop + 15 && mouseY < listTop + 144) {
                    int row = (int) ((mouseY - (listTop + 15)) / 21);
                    int index = playerScroll + row;
                    if (index >= 0 && index < players.size() && row < 6) {
                        selectedPlayerIndex = index;
                        transferConfirm = false;
                        EconomyClientState.resetTransfer();
                        return true;
                    }
                }
                if (mouseY >= ty + 168 && mouseY < ty + 194 && mouseX >= listRight - 42
                        && mouseX < listRight) {
                    if (mouseX < listRight - 20) playerScroll = Math.max(0, playerScroll - 1);
                    else playerScroll = Math.min(Math.max(0, players.size() - 6), playerScroll + 1);
                    return true;
                }
                int formX = tx + 190;
                int inputTop = ty + 92;
                if (mouseX >= formX && mouseX < right - 28
                        && mouseY >= inputTop && mouseY < inputTop + 27) {
                    transferAmountFocused = true;
                    return true;
                }
                transferAmountFocused = false;
                int actionTop = ty + 132;
                if (transferConfirm && mouseY >= actionTop + 29 && mouseY < actionTop + 50) {
                    if (mouseX >= formX && mouseX < formX + 118
                            && selectedPlayerIndex >= 0 && selectedPlayerIndex < players.size()
                            && validTransferAmount()) {
                        EconomyClientNetwork.transfer(players.get(selectedPlayerIndex).playerId(), transferAmount);
                        transferConfirm = false;
                        return true;
                    }
                    if (mouseX >= formX + 126 && mouseX < formX + 205) {
                        transferConfirm = false;
                        return true;
                    }
                } else if (!transferConfirm && mouseY >= actionTop + 8 && mouseY < actionTop + 34
                        && mouseX >= formX && mouseX < formX + 205
                        && selectedPlayerIndex >= 0 && selectedPlayerIndex < players.size()
                        && validTransferAmount()) {
                    transferConfirm = true;
                    return true;
                }
            }


            if (activeSection == 3) {
                int contractX = left + SIDEBAR_WIDTH + 18;
                int contractY = top + 65 + 46;
                int contractRight = right - 18;
                if (contractCreateMode) {
                    if (mouseX >= contractX + 8 && mouseX < contractRight - 8
                            && mouseY >= contractY + 40 && mouseY < contractY + 63) {
                        contractInputFocus = 0; return true;
                    }
                    if (mouseX >= contractX + 8 && mouseX < contractRight - 8
                            && mouseY >= contractY + 75 && mouseY < contractY + 111) {
                        contractInputFocus = 1; return true;
                    }
                    if (mouseX >= contractX + 8 && mouseX < contractX + 168
                            && mouseY >= contractY + 124 && mouseY < contractY + 147) {
                        contractInputFocus = 2; return true;
                    }
                    if (mouseY >= contractY + 166 && mouseY < contractY + 191) {
                        if (mouseX >= contractX + 8 && mouseX < contractX + 140) {
                            if (!contractTitle.isBlank() && !contractDescription.isBlank()
                                    && !contractReward.isBlank()) {
                                try {
                                    if (new BigDecimal(contractReward).signum() > 0) {
                                        contractFilter = 1;
                                        contractCreateMode = false;
                                        contractInputFocus = -1;
                                        EconomyClientState.setContractsLoading(1);
                                        EconomyClientNetwork.createContract(contractTitle, contractDescription, contractReward);
                                    }
                                } catch (NumberFormatException ignored) { }
                            }
                            return true;
                        }
                        if (mouseX >= contractX + 150 && mouseX < contractX + 240) {
                            contractCreateMode = false; contractInputFocus = -1; return true;
                        }
                    }
                    return true;
                }

                if (mouseY >= contractY + 1 && mouseY < contractY + 23) {
                    if (mouseX >= contractX + 4 && mouseX < contractX + 92) contractFilter = 0;
                    else if (mouseX >= contractX + 100 && mouseX < contractX + 212) contractFilter = 1;
                    else if (mouseX >= contractX + 220 && mouseX < contractX + 320) contractFilter = 2;
                    else if (mouseX >= contractRight - 112 && mouseX < contractRight - 8) {
                        contractCreateMode = true;
                        contractTitle = ""; contractDescription = ""; contractReward = "";
                        contractInputFocus = 0;
                        EconomyClientState.setContractOperation(null);
                        return true;
                    } else return true;
                    EconomyClientNetwork.requestContracts(contractFilter);
                    return true;
                }

                List<EconomyMessage.ContractEntry> contracts = EconomyClientState.contracts();
                for (int i = 0; i < contracts.size() && i < 3; i++) {
                    int cardY = contractY + 31 + i * 62;
                    if (mouseY >= cardY + 29 && mouseY < cardY + 50
                            && mouseX >= contractRight - 112 && mouseX < contractRight - 14) {
                        EconomyMessage.ContractEntry contract = contracts.get(i);
                        String action = switch (contractFilter) {
                            case 0 -> "ACCEPT";
                            case 1 -> "OPEN".equals(contract.status()) ? "CANCEL"
                                    : "SUBMITTED".equals(contract.status()) ? "COMPLETE" : "";
                            case 2 -> "ACCEPTED".equals(contract.status()) ? "SUBMIT" : "";
                            default -> "";
                        };
                        if (!action.isEmpty()) EconomyClientNetwork.contractAction(contract.id(), action);
                        return true;
                    }
                }
                return true;
            }

            if (activeSection == 9) {
                int offerX = left + SIDEBAR_WIDTH + 18;
                int offerY = top + 65 + 46;
                int offerRight = right - 18;
                List<EconomyMessage.RestrictedOfferEntry> offers = EconomyClientState.restrictedOffers();
                for (int row = 0; row < 3; row++) {
                    int index = restrictedOfferScroll + row;
                    if (index >= offers.size()) break;
                    int cardY = offerY + 27 + row * 62;
                    if (mouseY >= cardY + 29 && mouseY < cardY + 50
                            && mouseX >= offerRight - 112 && mouseX < offerRight - 14) {
                        EconomyMessage.RestrictedOfferEntry offer = offers.get(index);
                        if (!offer.cosmeticOwned() && "ACTIVE".equals(offer.status())
                                && offer.soldCount() < offer.totalSupply()
                                && !"PENDING".equals(EconomyClientState.restrictedOfferPurchaseStatus())) {
                            EconomyClientNetwork.buyRestrictedOffer(offer.id());
                        }
                        return true;
                    }
                }
                return true;
            }

            if (activeSection == 7 || activeSection == 8) {
                int shopX = left + SIDEBAR_WIDTH + 18;
                int shopY = top + 65 + 46;
                int shopRight = right - 18;
                int tabWidth = (shopRight - shopX - 16 - 12) / 5;
                if (mouseY >= shopY + 5 && mouseY < shopY + 24
                        && mouseX >= shopX + 8 && mouseX < shopRight - 8) {
                    int relative = (int) ((mouseX - (shopX + 8)) / (tabWidth + 3));
                    if (relative >= 0 && relative < 5) {
                        cosmeticRarityFilter = relative;
                        cosmeticScroll = 0;
                        selectedCosmeticId = null;
                        EconomyClientState.setCosmeticAction(null, null);
                    }
                    return true;
                }
                List<EconomyMessage.CosmeticEntry> filtered = EconomyClientState.cosmetics().stream()
                        .filter(item -> activeSection != 8 || EconomyClientState.ownedCosmetics().contains(item.id()))
                        .filter(item -> cosmeticRarityFilter == 0
                                || item.rarity().equals(rarityName(cosmeticRarityFilter)))
                        .toList();
                int gridX = shopX + 8;
                int gridY = shopY + 30;
                int gridRight = shopRight - 8;
                int gapX = 7;
                int gapY = 6;
                int cardWidth = (gridRight - gridX - gapX) / 2;
                int cardHeight = 100;
                int row = (int) ((mouseY - gridY) / (cardHeight + gapY));
                int column = (int) ((mouseX - gridX) / (cardWidth + gapX));
                if (row >= 0 && row < 2 && column >= 0 && column < 2
                        && mouseY < gridY + 2 * cardHeight + gapY
                        && mouseX < gridX + 2 * cardWidth + gapX) {
                    int index = (cosmeticScroll + row) * 2 + column;
                    if (index >= 0 && index < filtered.size()) {
                        EconomyMessage.CosmeticEntry item = filtered.get(index);
                        selectedCosmeticId = item.id();
                        int cardX = gridX + column * (cardWidth + gapX);
                        int cardY = gridY + row * (cardHeight + gapY);
                        boolean actionClick = mouseX >= cardX + cardWidth - 70
                                && mouseY >= cardY + 77 && mouseY < cardY + 96;
                        if (actionClick
                                && !"PENDING".equals(EconomyClientState.cosmeticActionCode())) {
                            if (EconomyClientState.ownedCosmetics().contains(item.id())) {
                                if (item.id().equals(EconomyClientState.equippedCosmetic()))
                                    EconomyClientNetwork.unequipCosmetic();
                                else
                                    EconomyClientNetwork.equipCosmetic(item.id());
                            } else {
                                EconomyClientNetwork.purchaseCosmetic(item.id());
                            }
                        } else {
                            EconomyClientState.setCosmeticAction(null, null);
                        }
                    }
                    return true;
                }
                return true;
            }

            if (activeSection == 6) {
                int historyX = left + SIDEBAR_WIDTH + 18;
                int historyRight = right - 18;
                int controlsY = top + panelHeight - 38 - 22;
                if (mouseY >= controlsY && mouseY < controlsY + 18) {
                    if (mouseX >= historyX + 10 && mouseX < historyX + 68
                            && EconomyClientState.historyPage() > 0) {
                        EconomyClientNetwork.requestHistory(EconomyClientState.historyPage() - 1);
                        return true;
                    }
                    if (mouseX >= historyRight - 72 && mouseX < historyRight - 14
                            && EconomyClientState.historyHasNext()) {
                        EconomyClientNetwork.requestHistory(EconomyClientState.historyPage() + 1);
                        return true;
                    }
                }
            }

        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (activeSection == 5 && metroDragging && button == 0) {
            float scale = getLayoutScale() * (0.001F + 0.999F * getAnimationProgress());
            metroPanX += (int) Math.round(dragX / scale);
            metroPanY += (int) Math.round(dragY / scale);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && metroDragging) {
            metroDragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeSection == 9) {
            float scale = getLayoutScale() * (0.001F + 0.999F * getAnimationProgress());
            double uiX = width / 2.0 + (mouseX - width / 2.0) / scale;
            double uiY = height / 2.0 + (mouseY - height / 2.0) / scale;
            int offerX = left + SIDEBAR_WIDTH + 18;
            int offerY = top + 65 + 46;
            int offerRight = left + panelWidth - 18;
            int offerBottom = top + panelHeight - 16;
            if (uiX >= offerX && uiX < offerRight && uiY >= offerY + 27 && uiY < offerBottom - 28) {
                int count = EconomyClientState.restrictedOffers().size();
                restrictedOfferScroll = Math.max(0, Math.min(Math.max(0, count - 3),
                        restrictedOfferScroll + (verticalAmount < 0 ? 1 : -1)));
                return true;
            }
        }
        if (activeSection == 7 || activeSection == 8) {
            float scale = getLayoutScale() * (0.001F + 0.999F * getAnimationProgress());
            double uiX = width / 2.0 + (mouseX - width / 2.0) / scale;
            double uiY = height / 2.0 + (mouseY - height / 2.0) / scale;
            int shopX = left + SIDEBAR_WIDTH + 18;
            int shopY = top + 65 + 46;
            int shopRight = left + panelWidth - 18;
            if (uiX >= shopX + 8 && uiX < shopRight - 8
                    && uiY >= shopY + 30 && uiY < shopY + 30 + 2 * 100 + 6) {
                List<EconomyMessage.CosmeticEntry> filtered = EconomyClientState.cosmetics().stream()
                        .filter(item -> activeSection != 8 || EconomyClientState.ownedCosmetics().contains(item.id()))
                        .filter(item -> cosmeticRarityFilter == 0
                                || item.rarity().equals(rarityName(cosmeticRarityFilter)))
                        .toList();
                int totalRows = (filtered.size() + 1) / 2;
                cosmeticScroll = Math.max(0, Math.min(Math.max(0, totalRows - 2),
                        cosmeticScroll + (verticalAmount < 0 ? 1 : -1)));
                return true;
            }
        }
        if (activeSection == 5) {
            float scale = getLayoutScale() * (0.001F + 0.999F * getAnimationProgress());
            double uiX = width / 2.0 + (mouseX - width / 2.0) / scale;
            double uiY = height / 2.0 + (mouseY - height / 2.0) / scale;
            if (uiX >= metroMapLeft() && uiX < metroMapRight()
                    && uiY >= metroMapTop() && uiY < metroMapBottom()) {
                metroZoom = Math.max(0.55F, Math.min(3.0F, metroZoom * (verticalAmount > 0 ? 1.12F : 0.89F)));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private float getAnimationProgress() {
        long now = Util.getMillis();
        if (closing) {
            long duration = Math.max(1L, Math.round(CLOSE_ANIMATION_MS * closingStartProgress));
            float elapsed = Math.min(1.0F, (float) (now - closingAt) / duration);
            return closingStartProgress * (1.0F - easeInOutCubic(elapsed));
        }
        float elapsed = Math.min(1.0F, (float) (now - openedAt) / OPEN_ANIMATION_MS);
        return easeInOutCubic(elapsed);
    }

    private static float easeOutQuint(float value) {
        float inverse = 1.0F - Math.max(0.0F, Math.min(1.0F, value));
        return 1.0F - inverse * inverse * inverse * inverse * inverse;
    }

    private static float easeInOutCubic(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        return t < 0.5F ? 4.0F * t * t * t
                : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0D) / 2.0F;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {

        if (activeSection == 3 && contractCreateMode && contractInputFocus >= 0 && !closing) {
            if (contractInputFocus == 0 && codePoint >= 32 && codePoint != 127 && contractTitle.length() < 80) {
                contractTitle += codePoint; return true;
            }
            if (contractInputFocus == 1 && codePoint >= 32 && codePoint != 127 && contractDescription.length() < 120) {
                contractDescription += codePoint; return true;
            }
            if (contractInputFocus == 2 && ((codePoint >= '0' && codePoint <= '9') || codePoint == '.' || codePoint == ',')
                    && contractReward.length() < 24) {
                contractReward += codePoint == ',' ? "." : Character.toString(codePoint); return true;
            }
        }
        if (activeSection == 2 && bankAmountFocused && !closing) {
            if ((codePoint >= '0' && codePoint <= '9' || codePoint == '.' || codePoint == ',')
                    && bankAmount.length() < 24) {
                bankAmount += codePoint == ',' ? "." : Character.toString(codePoint);
                return true;
            }
        }
        if (activeSection == 1 && transferAmountFocused && !closing) {
            if ((codePoint >= '0' && codePoint <= '9' || codePoint == '.' || codePoint == ',')
                    && transferAmount.length() < 24) {
                transferAmount += codePoint == ',' ? "." : Character.toString(codePoint);
                transferConfirm = false;
                EconomyClientState.resetTransfer();
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void tick() {
        super.tick();
        if (closing && getAnimationProgress() <= 0.0F) {
            net.minecraft.client.Minecraft.getInstance().setScreen(null);
        }
    }

    public void requestClose() {
        if (closing) {
            return;
        }
        closingStartProgress = getAnimationProgress();
        closingAt = Util.getMillis();
        closing = true;
    }

    @Override
    public void onClose() {
        requestClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {

        if (activeSection == 3 && contractCreateMode && contractInputFocus >= 0 && !closing
                && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (contractInputFocus == 0 && !contractTitle.isEmpty())
                contractTitle = contractTitle.substring(0, contractTitle.length() - 1);
            else if (contractInputFocus == 1 && !contractDescription.isEmpty())
                contractDescription = contractDescription.substring(0, contractDescription.length() - 1);
            else if (contractInputFocus == 2 && !contractReward.isEmpty())
                contractReward = contractReward.substring(0, contractReward.length() - 1);
            return true;
        }
        if (activeSection == 2 && bankAmountFocused && !closing
                && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!bankAmount.isEmpty()) bankAmount = bankAmount.substring(0, bankAmount.length() - 1);
            return true;
        }
        if (activeSection == 1 && transferAmountFocused && !closing
                && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!transferAmount.isEmpty()) transferAmount = transferAmount.substring(0, transferAmount.length() - 1);
            transferConfirm = false;
            return true;
        }
        // M is not a close shortcut: on a Russian keyboard it types "ь".
        // Close with Escape or the header close control.
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Section(String title, String description, String group) {
    }
}

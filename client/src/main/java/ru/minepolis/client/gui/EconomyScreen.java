package ru.minepolis.client.gui;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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
    // Calm graphite palette: low-contrast surfaces, restrained borders and a soft mint accent.
    private static final int PANEL_COLOR = 0xFF151C25;
    private static final int HEADER_COLOR = 0xFF1B2430;
    private static final int SIDEBAR_COLOR = 0xFF121922;
    private static final int CARD_COLOR = 0xFF202B36;
    private static final int NAV_SELECTED_COLOR = 0xFF263540;
    private static final int DIVIDER_COLOR = 0xFF303D49;
    private static final int ACCENT_COLOR = 0xFF91D8C6;
    private static final int TEXT_COLOR = 0xFFE7EEF2;
    private static final int MUTED_COLOR = 0xFF9BAAB6;
    private static final int MUTED_SUBTLE_COLOR = 0xFF748390;
    private static final int BORDER_COLOR = 0xFF3A4855;
    private static final int BORDER_MUTED_COLOR = 0xFF35414C;
    private static final int SUCCESS_COLOR = 0xFF8ACDB0;
    private static final int DANGER_COLOR = 0xFFE18F98;
    private static final int[] SECTION_COLORS = {
            SUCCESS_COLOR, 0xFF8DBBEA, 0xFFE3C38E, 0xFFB6A3DF, SUCCESS_COLOR,
            0xFFD69CBF, 0xFF8DBBEA, 0xFFE3C38E, 0xFFB6A3DF
    };
    private static final int SIDEBAR_WIDTH = 174;
    private static final int NAV_ROW_HEIGHT = 32;
    private static final int CORNER_RADIUS = 28;
    private static final long OPEN_ANIMATION_MS = 620L;
    private static final long CLOSE_ANIMATION_MS = 520L;
    private static final int OUTLINE_THICKNESS = 1;
    private static final DateTimeFormatter HISTORY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yy HH:mm").withZone(ZoneId.systemDefault());

    private static final List<Section> SECTIONS = List.of(
            new Section("Главная", "Ваш город начинается здесь.", "MINEPOLIS CENTRAL"),
            new Section("Переводы", "Перевод Арконов другим игрокам.", "ФИНАНСЫ"),
            new Section("Банк", "Перемещайте Арконы между кошельком и банковским счётом.", "ФИНАНСЫ"),
            new Section("Контракты", "Задания игроков и получение наград.", "ГОРОД"),
            new Section("Недвижимость", "Ваша недвижимость и доход от неё.", "ГОРОД"),
            new Section("Магазин аксессуаров", "Покупка и экипировка аксессуаров.", "КОЛЛЕКЦИЯ"),
            new Section("Моя коллекция", "Собранные и приобретённые предметы.", "КОЛЛЕКЦИЯ"),
            new Section("Схема метро", "Линии, станции и маршруты MinePolis.", "ГОРОД"),
            new Section("История операций", "Все поступления и расходы по счёту.", "ФИНАНСЫ")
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

    public EconomyScreen() {
        super(Component.literal("MinePolis"));
    }

    @Override
    protected void init() {
        EconomyClientNetwork.requestBalance();
        openedAt = Util.getMillis();

        // Keep one stable design coordinate system; the complete window scales to the available GUI space.
        panelWidth = 1000;
        panelHeight = 560;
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
                left + SIDEBAR_WIDTH + 1, bottom - 30, BORDER_COLOR);
        drawHeaderControl(graphics, uiMouseX, uiMouseY, right - 58, top + 16, "↻", true);
        drawHeaderControl(graphics, uiMouseX, uiMouseY, right - 30, top + 16, "×", false);

        graphics.drawString(font, Component.literal("MP").withStyle(Style.EMPTY.withBold(true)),
                left + 20, top + 19, 0xFFB36BFF);
        graphics.drawString(font, Component.literal("CENTRAL").withStyle(Style.EMPTY.withBold(true)),
                left + 49, top + 19, TEXT_COLOR);
        graphics.fill(left + 130, top + 12, left + 131, top + 44, DIVIDER_COLOR);
        String playerName = Minecraft.getInstance().player == null ? "Игрок"
                : Minecraft.getInstance().player.getGameProfile().getName();
        graphics.drawString(font, playerName, left + 146, top + 19, TEXT_COLOR);
        if (EconomyClientState.status() == EconomyClientState.Status.READY
                && EconomyClientState.balance() != null) {
            graphics.drawString(font, formatBankBalance(EconomyClientState.balance()) + " "
                    + EconomyClientState.currencySymbol(), right - 188, top + 19, ACCENT_COLOR);
        } else {
            graphics.drawString(font, "MinePolis", right - 188, top + 19, MUTED_COLOR);
        }

        renderNavigation(graphics, uiMouseX, uiMouseY);

        Section section = SECTIONS.get(activeSection);
        int contentY = top + 76;
        if (activeSection != 0) {
            graphics.drawString(font, section.group(), contentX, contentY - 10, ACCENT_COLOR);
            graphics.drawString(font, section.title(), contentX, contentY + 4, TEXT_COLOR);
            graphics.drawString(font, section.description(), contentX, contentY + 21, MUTED_COLOR);
        }

        if (activeSection == 0) {
            renderBalanceOverview(graphics, contentX, contentY, contentRight, uiMouseX, uiMouseY);
        } else if (activeSection == 8) {
            renderHistory(graphics, contentX, contentY + 46, contentRight, bottom);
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
        int navY = top + 62;
        int navWidth = SIDEBAR_WIDTH - 20;

        for (int i = 0; i < SECTIONS.size(); i++) {
            int rowY = navY + i * NAV_ROW_HEIGHT;
            boolean selected = i == activeSection;
            boolean hovered = mouseX >= navX && mouseX < navX + navWidth
                    && mouseY >= rowY && mouseY < rowY + NAV_ROW_HEIGHT - 3;

            float target = hovered ? 1.0F : 0.0F;
            hoverProgress[i] += (target - hoverProgress[i]) * 0.28F;
            int sectionColor = SECTION_COLORS[i];

            // Selected destination gets a quiet surface and a narrow accent rail.
            if (selected) {
                drawRoundedRect(graphics, navX + 2, rowY + 1,
                        navX + navWidth - 2, rowY + NAV_ROW_HEIGHT - 4, 7, NAV_SELECTED_COLOR);
                graphics.fill(navX + 2, rowY + 5, navX + 4, rowY + NAV_ROW_HEIGHT - 8, ACCENT_COLOR);
            }
            int color = lerpColor(selected ? TEXT_COLOR : MUTED_COLOR,
                    sectionColor, hoverProgress[i]);
            graphics.drawString(font, SECTIONS.get(i).title(), navX + 10, rowY + 8, color);
        }
    }

    private void renderBalanceOverview(GuiGraphics graphics, int x, int y, int right,
                                        int mouseX, int mouseY) {
        int heroBottom = y + 91;
        drawRoundedRect(graphics, x, y, right, heroBottom, 14, 0xFF35264C);
        drawRoundedRect(graphics, x + 1, y + 1, right - 1, heroBottom - 1, 13, 0xFF211D35);
        graphics.fill(x + 2, heroBottom - 23, right - 2, heroBottom - 2, 0xFF29243D);
        int skylineBase = heroBottom - 23;
        int[] bx = {right - 258, right - 229, right - 196, right - 163, right - 133, right - 98, right - 62, right - 34};
        int[] bh = {27, 42, 34, 57, 39, 49, 31, 23};
        for (int i = 0; i < bx.length; i++) {
            graphics.fill(bx[i], skylineBase - bh[i], bx[i] + 19, skylineBase, 0xFF403653);
            graphics.fill(bx[i] + 4, skylineBase - bh[i] + 7, bx[i] + 7, skylineBase - 3, 0xFF8A6BA9);
            graphics.fill(bx[i] + 12, skylineBase - bh[i] + 12, bx[i] + 15, skylineBase - 3, 0xFF8A6BA9);
        }
        graphics.drawString(font, "ДОБРО ПОЖАЛОВАТЬ В MINEPOLIS", x + 20, y + 17, TEXT_COLOR);
        graphics.drawString(font, "Строй. Развивайся. Создавай своё будущее.", x + 20, y + 40, MUTED_COLOR);
        drawContractButton(graphics, x + 20, y + 60, 112, 22, "ОТКРЫТЬ БАНК  →", true,
                mouseX, mouseY, 0xFFB77AFF);

        int statsY = heroBottom + 10;
        int statsBottom = statsY + 57;
        int gap = 9;
        int statWidth = (right - x - gap * 2) / 3;
        for (int i = 0; i < 3; i++) {
            int sx = x + i * (statWidth + gap);
            drawRoundedRect(graphics, sx, statsY, sx + statWidth, statsBottom, 10, BORDER_COLOR);
            drawRoundedRect(graphics, sx + 1, statsY + 1, sx + statWidth - 1, statsBottom - 1, 9, CARD_COLOR);
        }
        graphics.drawString(font, "ВАШ БАЛАНС", x + 14, statsY + 10, MUTED_COLOR);
        if (EconomyClientState.balance() != null) {
            graphics.drawString(font, formatBankBalance(EconomyClientState.balance()) + " "
                    + EconomyClientState.currencySymbol(), x + 14, statsY + 31, TEXT_COLOR);
        } else {
            graphics.drawString(font, "Загрузка…", x + 14, statsY + 31, MUTED_COLOR);
        }
        int sx2 = x + statWidth + gap;
        graphics.drawString(font, "ГОРОДСКОЙ БАНК", sx2 + 14, statsY + 10, MUTED_COLOR);
        graphics.drawString(font, "Переводы и накопления", sx2 + 14, statsY + 31, TEXT_COLOR);
        int sx3 = x + (statWidth + gap) * 2;
        graphics.drawString(font, "MINEPOLIS", sx3 + 14, statsY + 10, MUTED_COLOR);
        graphics.drawString(font, "Городская система", sx3 + 14, statsY + 31, TEXT_COLOR);

        int cardsY = statsBottom + 12;
        int cardGap = 9;
        int cardWidth = (right - x - cardGap * 3) / 4;
        int cardHeight = 91;
        int[] targets = {2, 7, 3, 1, 4, 5, 6, 8};
        String[] names = {"БАНК", "МЕТРО", "КОНТРАКТЫ", "ПЕРЕВОДЫ",
                "НЕДВИЖИМОСТЬ", "АКСЕССУАРЫ", "КОЛЛЕКЦИЯ", "ИСТОРИЯ"};
        String[] subtitles = {"Переводы и финансы", "Схема и маршруты", "Работа и награды", "Отправить Арконы",
                "Покупка и аренда", "Магазин предметов", "Ваши предметы", "Все операции"};
        int[] accents = {0xFFB68CFF, 0xFF8EA8FF, 0xFFE0B17B, 0xFF8BCBB8,
                0xFFB68CFF, 0xFF9DB6EA, 0xFFD59CC2, 0xFF91D8C6};
        for (int i = 0; i < targets.length; i++) {
            int col = i % 4;
            int row = i / 4;
            int cx = x + col * (cardWidth + cardGap);
            int cy = cardsY + row * (cardHeight + 9);
            boolean hovered = mouseX >= cx && mouseX < cx + cardWidth
                    && mouseY >= cy && mouseY < cy + cardHeight;
            drawRoundedRect(graphics, cx, cy, cx + cardWidth, cy + cardHeight, 10,
                    hovered ? accents[i] : BORDER_COLOR);
            drawRoundedRect(graphics, cx + 1, cy + 1, cx + cardWidth - 1, cy + cardHeight - 1, 9,
                    hovered ? NAV_SELECTED_COLOR : CARD_COLOR);
            graphics.fill(cx + 12, cy + 12, cx + 15, cy + cardHeight - 12, accents[i]);
            graphics.drawString(font, names[i], cx + 23, cy + 28,
                    hovered ? accents[i] : TEXT_COLOR);
            graphics.drawString(font, subtitles[i], cx + 23, cy + 51, MUTED_COLOR);
            graphics.drawString(font, "→", cx + cardWidth - 19, cy + 68,
                    hovered ? accents[i] : MUTED_COLOR);
        }
    }

    private void renderHistory(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 38;
        graphics.fill(x, y, right, cardBottom, CARD_COLOR);
        drawBorder(graphics, x, y, right, cardBottom, BORDER_COLOR);
        graphics.drawString(font, "ПОСЛЕДНИЕ ОПЕРАЦИИ", x + 12, y + 9, TEXT_COLOR);

        switch (EconomyClientState.historyStatus()) {
            case IDLE, LOADING -> drawCenteredText(graphics, "Загрузка истории...",
                    (x + right) / 2, y + 92, MUTED_COLOR);
            case ERROR -> graphics.drawCenteredString(font, "История временно недоступна",
                    (x + right) / 2, y + 92, DANGER_COLOR);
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
                        int amountColor = positive ? SUCCESS_COLOR : DANGER_COLOR;
                        String other = font.plainSubstrByWidth(entry.counterpartyName(), 112);
                        String amount = (positive ? "+" : "−") + entry.amount() + " " + EconomyClientState.currencySymbol();
                        String date = HISTORY_DATE_FORMAT.format(Instant.ofEpochMilli(entry.createdAtEpochMilli()));
                        graphics.drawString(font, label, x + 12, rowY, TEXT_COLOR);
                        graphics.drawString(font, other, x + 105, rowY, MUTED_COLOR);
                        graphics.drawString(font, date, x + 238, rowY, MUTED_SUBTLE_COLOR);
                        graphics.drawString(font, font.plainSubstrByWidth(amount, 86),
                                right - 96, rowY, amountColor);
                        if (i < entries.size() - 1)
                            graphics.fill(x + 10, rowY + 13, right - 10, rowY + 14, DIVIDER_COLOR);
                    }
                }
            }
        }

        int controlsY = cardBottom - 22;
        int previousX = x + 10;
        int nextX = right - 72;
        drawBorder(graphics, previousX, controlsY, previousX + 58, controlsY + 18, BORDER_MUTED_COLOR);
        drawBorder(graphics, nextX, controlsY, nextX + 58, controlsY + 18, BORDER_MUTED_COLOR);
        graphics.drawCenteredString(font, "‹ Назад", previousX + 29, controlsY + 5,
                EconomyClientState.historyPage() > 0 ? TEXT_COLOR : BORDER_MUTED_COLOR);
        graphics.drawCenteredString(font, "Далее ›", nextX + 29, controlsY + 5,
                EconomyClientState.historyHasNext() ? TEXT_COLOR : BORDER_MUTED_COLOR);
        graphics.drawCenteredString(font, "Страница " + (EconomyClientState.historyPage() + 1),
                (x + right) / 2, controlsY + 5, MUTED_COLOR);
    }

    private void renderTransfers(GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = bottom - 38;
        graphics.fill(x, y, right, cardBottom, CARD_COLOR);
        drawBorder(graphics, x, y, right, cardBottom, BORDER_COLOR);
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
            graphics.drawString(font, "Список недоступен", listLeft + 4, listTop + 28, DANGER_COLOR);
        } else if (players.isEmpty()) {
            graphics.drawString(font, "Нет игроков онлайн", listLeft + 4, listTop + 28, MUTED_COLOR);
        } else {
            int visible = Math.min(6, players.size() - playerScroll);
            for (int i = 0; i < visible; i++) {
                int index = playerScroll + i;
                int rowY = listTop + 18 + i * 21;
                boolean selected = index == selectedPlayerIndex;
                if (selected) graphics.fill(listLeft, rowY - 3, listRight, rowY + 16, NAV_SELECTED_COLOR);
                graphics.drawString(font, players.get(index).name(), listLeft + 7, rowY + 2,
                        selected ? 0xFF8DBBEA : TEXT_COLOR);
            }
            graphics.drawString(font, (playerScroll + 1) + "–" + (playerScroll + visible)
                    + " / " + players.size(), listLeft + 4, y + 177, MUTED_COLOR);
            graphics.drawString(font, "‹", listRight - 35, y + 177,
                    playerScroll > 0 ? TEXT_COLOR : BORDER_MUTED_COLOR);
            graphics.drawString(font, "›", listRight - 15, y + 177,
                    playerScroll + 6 < players.size() ? TEXT_COLOR : BORDER_MUTED_COLOR);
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
                transferAmountFocused ? 0xFF8DBBEA : BORDER_COLOR);
        String amountText = transferAmount.isEmpty() ? "Например, 125.50" : transferAmount;
        graphics.drawString(font, amountText, formX + 8, inputTop + 9,
                transferAmount.isEmpty() ? MUTED_SUBTLE_COLOR : TEXT_COLOR);
        if (transferAmountFocused && (Util.getMillis() / 500L) % 2L == 0L) {
            int cursorX = formX + 8 + font.width(transferAmount);
            graphics.fill(cursorX, inputTop + 7, cursorX + 1, inputTop + 20, TEXT_COLOR);
        }

        int actionTop = y + 132;
        if (transferConfirm) {
            graphics.drawString(font, "Подтверди перевод:", formX, actionTop - 8, 0xFFE3C38E);
            graphics.drawString(font, transferAmount + " ✦ → " + selectedName,
                    formX, actionTop + 8, TEXT_COLOR);
            drawBorder(graphics, formX, actionTop + 29, formX + 118, actionTop + 50, SUCCESS_COLOR);
            graphics.drawCenteredString(font, "Подтвердить", formX + 59, actionTop + 36, SUCCESS_COLOR);
            drawBorder(graphics, formX + 126, actionTop + 29, formX + 205, actionTop + 50, MUTED_SUBTLE_COLOR);
            graphics.drawCenteredString(font, "Отмена", formX + 165, actionTop + 36, MUTED_COLOR);
        } else {
            drawBorder(graphics, formX, actionTop + 8, formX + 205, actionTop + 34, BORDER_COLOR);
            graphics.drawCenteredString(font, "Продолжить", formX + 102, actionTop + 17,
                    selectedPlayerIndex >= 0 && validTransferAmount() ? 0xFF8DBBEA : MUTED_SUBTLE_COLOR);
        }

        switch (EconomyClientState.transferStatus()) {
            case PENDING -> graphics.drawString(font, "Выполняем перевод...", formX, y + 195, MUTED_COLOR);
            case SUCCESS -> graphics.drawString(font, "Перевод выполнен: " +
                    EconomyClientState.transferRecipient(), formX, y + 195, SUCCESS_COLOR);
            case ERROR -> graphics.drawString(font, transferErrorText(EconomyClientState.transferCode()),
                    formX, y + 195, DANGER_COLOR);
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

        graphics.fill(x, y, middle - 5, cardBottom, CARD_COLOR);
        drawBorder(graphics, x, y, middle - 5, cardBottom, BORDER_COLOR);
        graphics.fill(middle + 5, y, right, cardBottom, CARD_COLOR);
        drawBorder(graphics, middle + 5, y, right, cardBottom, BORDER_COLOR);

        graphics.drawString(font, "ИГРОВОЙ КОШЕЛЁК", x + 12, y + 11, MUTED_COLOR);
        graphics.drawString(font, "БАНКОВСКИЙ СЧЁТ", middle + 17, y + 11, MUTED_COLOR);
        graphics.drawString(font, formatBankBalance(EconomyClientState.balance()),
                x + 12, y + 35, TEXT_COLOR);
        graphics.drawString(font, formatBankBalance(EconomyClientState.bankBalance()),
                middle + 17, y + 35, 0xFF8DBBEA);
        graphics.drawString(font, EconomyClientState.currencySymbol() + "  "
                        + CurrencyFormatter.formatName(
                        EconomyClientState.bankBalance() == null ? BigDecimal.ZERO : EconomyClientState.bankBalance(),
                        EconomyClientState.currencyName()),
                middle + 17, y + 55, ACCENT_COLOR);

        int operationTop = y + 90;
        int operationBottom = Math.min(y + 211, bottom - 38);
        graphics.fill(x, operationTop, right, operationBottom, CARD_COLOR);
        drawBorder(graphics, x, operationTop, right, operationBottom, BORDER_COLOR);
        graphics.drawString(font, "ОПЕРАЦИЯ СО СЧЁТОМ", x + 12, operationTop + 10, TEXT_COLOR);
        graphics.drawString(font, "СУММА В АРКОНАХ", x + 12, operationTop + 34, MUTED_COLOR);

        int inputTop = operationTop + 49;
        drawBorder(graphics, x + 12, inputTop, right - 12, inputTop + 27,
                bankAmountFocused ? 0xFF8DBBEA : BORDER_COLOR);
        String input = bankAmount.isEmpty() ? "Введите сумму" : bankAmount;
        graphics.drawString(font, input, x + 21, inputTop + 9,
                bankAmount.isEmpty() ? MUTED_SUBTLE_COLOR : TEXT_COLOR);
        if (bankAmountFocused && (Util.getMillis() / 500L) % 2L == 0L) {
            int cursorX = x + 21 + font.width(bankAmount);
            graphics.fill(cursorX, inputTop + 7, cursorX + 1, inputTop + 20, TEXT_COLOR);
        }

        int buttonTop = operationTop + 84;
        int buttonMiddle = (x + right) / 2;
        boolean pending = EconomyClientState.bankOperationStatus()
                == EconomyClientState.BankOperationStatus.PENDING;
        boolean actionable = !pending && validBankAmount();
        drawBorder(graphics, x + 12, buttonTop, buttonMiddle - 5, buttonTop + 25, 0xFF547D70);
        drawBorder(graphics, buttonMiddle + 5, buttonTop, right - 12, buttonTop + 25, 0xFF536D88);
        graphics.drawCenteredString(font, "Положить в банк",
                (x + 12 + buttonMiddle - 5) / 2, buttonTop + 8,
                actionable ? SUCCESS_COLOR : BORDER_MUTED_COLOR);
        graphics.drawCenteredString(font, "Снять в кошелёк",
                (buttonMiddle + 5 + right - 12) / 2, buttonTop + 8,
                actionable ? 0xFF8DBBEA : BORDER_MUTED_COLOR);

        int statusY = buttonTop + 27;
        switch (EconomyClientState.bankStatus()) {
            case IDLE, LOADING -> graphics.drawString(font, "Загружаем банковский счёт...",
                    x + 12, statusY, MUTED_COLOR);
            case ERROR -> graphics.drawString(font, "Не удалось загрузить банковский счёт.",
                    x + 12, statusY, DANGER_COLOR);
            case READY -> {
                switch (EconomyClientState.bankOperationStatus()) {
                    case PENDING -> graphics.drawString(font, "Проводим операцию...",
                            x + 12, statusY, MUTED_COLOR);
                    case SUCCESS -> graphics.drawString(font, "Операция выполнена успешно.",
                            x + 12, statusY, SUCCESS_COLOR);
                    case ERROR -> graphics.drawString(font, bankOperationErrorText(
                                    EconomyClientState.bankOperationCode()),
                            x + 12, statusY, DANGER_COLOR);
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

    private void renderSectionPlaceholder(
            GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = Math.min(y + 104, bottom - 38);
        graphics.fill(x, y, right, cardBottom, CARD_COLOR);
        drawBorder(graphics, x, y, right, cardBottom, BORDER_COLOR);
        graphics.drawString(font, "СКОРО",
                x + 14, y + 18, ACCENT_COLOR);
        graphics.drawString(font, "Этот раздел готовится к запуску.",
                x + 14, y + 42, TEXT_COLOR);

        if (activeSection == 7) {
            graphics.drawString(font, "СХЕМА МЕТРО",
                    x + 14, y + 78, TEXT_COLOR);
        }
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
                    mouseX, mouseY, SUCCESS_COLOR);
            drawContractButton(graphics, x + 150, y + 166, 90, 25, "ОТМЕНА", true,
                    mouseX, mouseY, TEXT_COLOR);
            if (EconomyClientState.contractOperationCode() != null
                    && !"PENDING".equals(EconomyClientState.contractOperationCode())) {
                graphics.drawString(font, contractStatusText(EconomyClientState.contractOperationCode()),
                        x + 252, y + 174, DANGER_COLOR);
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
            graphics.drawCenteredString(font, "НЕ УДАЛОСЬ ЗАГРУЗИТЬ ЗАЯВКИ", (x + right) / 2, y + 100, DANGER_COLOR);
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
            graphics.fill(x + 4, cardY, right - 4, cardY + 56, CARD_COLOR);
            drawBorder(graphics, x + 4, cardY, right - 4, cardY + 56, BORDER_COLOR);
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
            graphics.drawString(font, contractStatusText(op), x + 8, bottom - 28, DANGER_COLOR);
        }
    }

    private void drawContractInput(GuiGraphics graphics, int x, int y, int width, int height,
                                   String placeholder, String value, boolean focused) {
        graphics.fill(x, y, x + width, y + height, CARD_COLOR);
        drawBorder(graphics, x, y, x + width, y + height, focused ? SECTION_COLORS[3] : BORDER_COLOR);
        String shown = value.isEmpty() ? placeholder : value;
        graphics.drawString(font, trimContractText(shown, Math.max(8, (width - 16) / 6)),
                x + 8, y + (height - 8) / 2, value.isEmpty() ? MUTED_COLOR : TEXT_COLOR);
    }

    private void drawContractButton(GuiGraphics graphics, int x, int y, int width, int height,
                                    String label, boolean enabled, int mouseX, int mouseY, int accent) {
        boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        drawBorder(graphics, x, y, x + width, y + height, BORDER_COLOR);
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
        return Math.max(0.1F, Math.min(1.0F,
                Math.min(availableWidth / 1000.0F, availableHeight / 560.0F)));
    }

    private void drawHeaderControl(GuiGraphics graphics, int mouseX, int mouseY,
                                   int x, int y, String label, boolean refresh) {
        boolean hovered = mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24;
        int accent = refresh ? SUCCESS_COLOR : DANGER_COLOR;
        graphics.pose().pushPose();
        graphics.pose().translate(x + 12.0F, y + 12.0F, 0.0F);
        float glyphScale = refresh ? 1.45F : 1.35F;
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
                right - OUTLINE_THICKNESS, bottom - OUTLINE_THICKNESS, 9, CARD_COLOR);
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
            if (mouseY >= top + 16 && mouseY < top + 40) {
                if (mouseX >= right - 58 && mouseX < right - 34) {
                    if (activeSection == 8) EconomyClientNetwork.requestHistory(EconomyClientState.historyPage());
                    else if (activeSection == 1) EconomyClientNetwork.requestPlayers();
                    else if (activeSection == 2) EconomyClientNetwork.requestBankBalance();
                    else if (activeSection == 3) EconomyClientNetwork.requestContracts(contractFilter);
                    else EconomyClientNetwork.requestBalance();
                    return true;
                }
                if (mouseX >= right - 30 && mouseX < right - 6) {
                    onClose();
                    return true;
                }
            }


            int navX = left + 10;
            int navY = top + 62;
            int navWidth = SIDEBAR_WIDTH - 20;
            if (mouseX >= navX && mouseX < navX + navWidth
                    && mouseY >= navY && mouseY < navY + SECTIONS.size() * NAV_ROW_HEIGHT) {
                int index = (int) ((mouseY - navY) / NAV_ROW_HEIGHT);
                if (index >= 0 && index < SECTIONS.size()
                        && mouseY < navY + index * NAV_ROW_HEIGHT + NAV_ROW_HEIGHT - 3) {
                    if (activeSection == 2 && index != 2) bankAmountFocused = false;
                    activeSection = index;
                    if (activeSection == 8) EconomyClientNetwork.requestHistory(0);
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
                int overviewY = top + 76;
                int heroBottom = overviewY + 91;
                if (mouseY >= overviewY + 60 && mouseY < overviewY + 82
                        && mouseX >= overviewX + 20 && mouseX < overviewX + 132) {
                    activeSection = 2;
                    EconomyClientNetwork.requestBankBalance();
                    return true;
                }
                int statsBottom = heroBottom + 10 + 57;
                int cardsY = statsBottom + 12;
                int cardGap = 9;
                int cardWidth = (right - 18 - overviewX - cardGap * 3) / 4;
                int cardHeight = 91;
                if (mouseY >= cardsY && mouseY < cardsY + cardHeight * 2 + 9) {
                    int row = (mouseY - cardsY) / (cardHeight + 9);
                    int col = (mouseX - overviewX) / (cardWidth + cardGap);
                    if (row >= 0 && row < 2 && col >= 0 && col < 4) {
                        int[] targets = {2, 7, 3, 1, 4, 5, 6, 8};
                        activeSection = targets[row * 4 + col];
                        if (activeSection == 1) {
                            EconomyClientNetwork.requestPlayers();
                            selectedPlayerIndex = -1;
                            playerScroll = 0;
                            transferConfirm = false;
                        } else if (activeSection == 2) {
                            EconomyClientNetwork.requestBankBalance();
                        } else if (activeSection == 3) {
                            contractFilter = 0;
                            contractCreateMode = false;
                            contractInputFocus = -1;
                            EconomyClientNetwork.requestContracts(0);
                        } else if (activeSection == 8) {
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

            if (activeSection == 8) {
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
        // M is intentionally not a close shortcut: on a Russian keyboard it types "ь".
        // The portal closes with Escape or the header close control.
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

package ru.minepolis.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.client.network.EconomyClientState;
import ru.minepolis.common.CurrencyFormatter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

import java.util.List;

/**
 * Main MinePolis economy window.
 *
 * This screen displays server-provided account data. It never calculates
 * or changes authoritative balances on the client.
 */
public final class EconomyScreen extends Screen {

    private static final int PANEL_WIDTH = 560;
    private static final int PANEL_HEIGHT = 340;
    private static final int PANEL_COLOR = 0xF0181B24;
    private static final int HEADER_COLOR = 0xFF202633;
    private static final int SIDEBAR_COLOR = 0xFF151922;
    private static final int ACCENT_COLOR = 0xFFB58BFF;
    private static final int TEXT_COLOR = 0xFFF1F2F6;
    private static final int MUTED_COLOR = 0xFF9AA3B2;

    private static final List<Section> SECTIONS = List.of(
            new Section("Мой баланс", "Ваш счёт и доступные средства."),
            new Section("Переводы", "Перевод Арконов другим игрокам."),
            new Section("Банк", "Вклады, накопления, проценты и снятие средств."),
            new Section("Контракты", "Задания игроков и получение наград."),
            new Section("Недвижимость", "Ваша недвижимость и доход от неё."),
            new Section("Магазин аксессуаров", "Покупка и экипировка аксессуаров."),
            new Section("Моя коллекция", "Собранные и приобретённые предметы."),
            new Section("Схема метро", "Линии, станции и маршруты MinePolis."),
            new Section("История операций", "Все поступления и расходы по счёту.")
    );

    private int left;
    private int top;
    private int activeSection;

    public EconomyScreen() {
        super(Component.literal("MinePolis Economy"));
    }

    @Override
    protected void init() {
        EconomyClientNetwork.requestBalance();
        left = (width - PANEL_WIDTH) / 2;
        top = (height - PANEL_HEIGHT) / 2;

        for (int i = 0; i < SECTIONS.size(); i++) {
            final int sectionIndex = i;
            int buttonY = top + 55 + i * 27;

            addRenderableWidget(Button.builder(
                    Component.literal(SECTIONS.get(i).title()),
                    button -> activeSection = sectionIndex
            ).bounds(left + 14, buttonY, 150, 23).build());
        }

        addRenderableWidget(Button.builder(
                Component.literal("×"),
                button -> onClose()
        ).bounds(left + PANEL_WIDTH - 34, top + 12, 22, 22).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);

        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;

        graphics.fill(left, top, right, bottom, PANEL_COLOR);
        graphics.fill(left, top, right, top + 44, HEADER_COLOR);
        graphics.fill(left, top + 44, left + 178, bottom, SIDEBAR_COLOR);
        graphics.fill(left + 178, top + 44, left + 180, bottom, 0xFF303847);

        graphics.drawString(font, "MINEPOLIS", left + 18, top + 13, TEXT_COLOR);
        graphics.drawString(font, "ЭКОНОМИКА", left + 18, top + 27, ACCENT_COLOR);
        graphics.drawString(font, "АРКОНЫ  •  ЭКОСИСТЕМА ГОРОДА",
                left + 205, top + 18, MUTED_COLOR);

        Section section = SECTIONS.get(activeSection);
        int contentX = left + 202;
        int contentY = top + 70;

        graphics.drawString(font, section.title(), contentX, contentY, TEXT_COLOR);
        graphics.drawString(font, section.description(),
                contentX, contentY + 22, MUTED_COLOR);

        if (activeSection == 0) {
            renderBalanceOverview(graphics, contentX, contentY + 62);
        } else {
            renderComingSoon(graphics, contentX, contentY + 70);
        }

        graphics.drawString(font, "M  —  ОТКРЫТЬ / ЗАКРЫТЬ",
                left + 18, bottom - 19, MUTED_COLOR);
        graphics.drawString(font, "ДАННЫЕ ПРИНАДЛЕЖАТ СЕРВЕРУ",
                left + 350, bottom - 19, MUTED_COLOR);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderBalanceOverview(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, left + PANEL_WIDTH - 22, y + 112, 0xFF222A37);
        graphics.drawString(font, "ТЕКУЩИЙ БАЛАНС", x + 16, y + 15, MUTED_COLOR);
        switch (EconomyClientState.status()) {
            case READY -> {
                BigDecimal balance = EconomyClientState.balance();
                String pattern = EconomyClientState.decimalPlaces() == 0
                        ? "#,##0"
                        : "#,##0." + "0".repeat(EconomyClientState.decimalPlaces());
                DecimalFormat format = new DecimalFormat(pattern,
                        DecimalFormatSymbols.getInstance(Locale.US));
                graphics.drawString(font, format.format(balance),
                        x + 16, y + 39, TEXT_COLOR);
                graphics.drawString(font,
                        EconomyClientState.currencySymbol() + "  " + CurrencyFormatter.formatName(balance, EconomyClientState.currencyName()),
                        x + 16, y + 62, ACCENT_COLOR);
                graphics.drawString(font, "Данные получены с сервера Paper",
                        x + 16, y + 88, MUTED_COLOR);
            }
            case LOADING -> {
                graphics.drawString(font, "Загрузка баланса...",
                        x + 16, y + 39, TEXT_COLOR);
                graphics.drawString(font, "Запрос отправлен серверу MinePolis",
                        x + 16, y + 70, MUTED_COLOR);
            }
            case ERROR -> {
                graphics.drawString(font, "Баланс временно недоступен",
                        x + 16, y + 39, 0xFFFF7777);
                graphics.drawString(font, "Код: " + EconomyClientState.errorCode(),
                        x + 16, y + 70, MUTED_COLOR);
            }
            case IDLE -> graphics.drawString(font, "Ожидание запроса...",
                    x + 16, y + 39, MUTED_COLOR);
        }
    }

    private void renderComingSoon(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, left + PANEL_WIDTH - 22, y + 112, 0xFF222A37);
        graphics.drawString(font, "РАЗДЕЛ ПОДГОТАВЛИВАЕТСЯ",
                x + 16, y + 20, ACCENT_COLOR);
        graphics.drawString(font, "Здесь появятся реальные данные и действия.",
                x + 16, y + 46, TEXT_COLOR);
        graphics.drawString(font, "Интерфейс не использует фиктивные значения.",
                x + 16, y + 70, MUTED_COLOR);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Section(String title, String description) {
    }
}

package ru.minepolis.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.client.network.EconomyClientState;
import ru.minepolis.common.CurrencyFormatter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * Main MinePolis window. Navigation is deliberately independent from the
 * economy features so city sections (including the metro scheme) stay present
 * while their server-backed functionality is developed.
 */
public final class EconomyScreen extends Screen {

    private static final int PANEL_COLOR = 0xFF25282E;
    private static final int HEADER_COLOR = 0xFF2B2E34;
    private static final int SIDEBAR_COLOR = 0xFF202329;
    private static final int ACCENT_COLOR = 0xFF9BCBFF;
    private static final int TEXT_COLOR = 0xFFF4F5F7;
    private static final int MUTED_COLOR = 0xFFB0B5BE;
    private static final int SELECTED_COLOR = 0xFF343A43;
    private static final int HOVER_COLOR = 0xFF30363E;
    private static final int BORDER_COLOR = 0xFF777E88;
    private static final int[] SECTION_COLORS = {
            0xFF65D6A0, 0xFF73B7FF, 0xFFFFC96B, 0xFFB99AFF, 0xFF65D6A0,
            0xFFEE91C5, 0xFF73B7FF, 0xFFFFC96B, 0xFFB99AFF
    };
    private static final int SIDEBAR_WIDTH = 190;
    private static final int NAV_ROW_HEIGHT = 31;

    private static final List<Section> SECTIONS = List.of(
            new Section("Мой баланс", "Ваш счёт и доступные средства.", "ФИНАНСЫ"),
            new Section("Переводы", "Перевод Арконов другим игрокам.", "ФИНАНСЫ"),
            new Section("Банк", "Вклады, накопления, проценты и снятие средств.", "ФИНАНСЫ"),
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
    private int pressedSection = -1;
    private long pressStartedAt;

    public EconomyScreen() {
        super(Component.literal("MinePolis"));
    }

    @Override
    protected void init() {
        EconomyClientNetwork.requestBalance();

        panelWidth = Math.min(720, width - 24);
        panelHeight = Math.min(420, height - 24);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;

        // Header controls are drawn manually to keep the same visual language as the portal.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Use a crisp dim overlay instead of Minecraft's blurred screen background.
        graphics.fill(0, 0, width, height, 0xC0101216);

        int right = left + panelWidth;
        int bottom = top + panelHeight;
        int contentX = left + SIDEBAR_WIDTH + 24;
        int contentRight = right - 22;

        graphics.fill(left, top, right, bottom, PANEL_COLOR);
        drawBorder(graphics, left, top, right, bottom, BORDER_COLOR);
        graphics.fill(left, top, right, top + 52, HEADER_COLOR);
        graphics.fill(left, top + 52, left + SIDEBAR_WIDTH, bottom, SIDEBAR_COLOR);
        graphics.fill(left + SIDEBAR_WIDTH, top + 52,
                left + SIDEBAR_WIDTH + 1, bottom, 0xFF303847);
        drawHeaderControl(graphics, mouseX, mouseY, right - 66, top + 14, "↻", true);
        drawHeaderControl(graphics, mouseX, mouseY, right - 36, top + 14, "×", false);

        graphics.drawString(font, "MINEPOLIS", left + 18, top + 13, TEXT_COLOR);
        graphics.drawString(font, "ГОРОДСКАЯ СИСТЕМА", left + 18, top + 29, ACCENT_COLOR);
        graphics.drawString(font, "ЕДИНЫЙ ПОРТАЛ ГОРОДА",
                contentX, top + 21, MUTED_COLOR);

        renderNavigation(graphics, mouseX, mouseY);

        Section section = SECTIONS.get(activeSection);
        int contentY = top + 82;
        graphics.drawString(font, section.group(), contentX, contentY - 15, ACCENT_COLOR);
        graphics.drawString(font, section.title(), contentX, contentY + 2, TEXT_COLOR);
        graphics.drawString(font, section.description(), contentX, contentY + 22, MUTED_COLOR);

        if (activeSection == 0) {
            renderBalanceOverview(graphics, contentX, contentY + 62, contentRight);
        } else {
            renderSectionPlaceholder(graphics, contentX, contentY + 62, contentRight, bottom);
        }

        graphics.fill(left, bottom - 30, right, bottom, 0xFF1D2025);
        graphics.drawString(font, "M  —  ОТКРЫТЬ / ЗАКРЫТЬ",
                left + 18, bottom - 18, MUTED_COLOR);
        graphics.drawString(font, "СЕРВЕР ЯВЛЯЕТСЯ ИСТОЧНИКОМ ДАННЫХ",
                Math.max(contentX, right - 270), bottom - 18, MUTED_COLOR);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderNavigation(GuiGraphics graphics, int mouseX, int mouseY) {
        int navX = left + 10;
        int navY = top + 64;
        int navWidth = SIDEBAR_WIDTH - 20;

        for (int i = 0; i < SECTIONS.size(); i++) {
            int rowY = navY + i * NAV_ROW_HEIGHT;
            boolean selected = i == activeSection;
            boolean hovered = mouseX >= navX && mouseX < navX + navWidth
                    && mouseY >= rowY && mouseY < rowY + NAV_ROW_HEIGHT - 3;

            float target = hovered || selected ? 1.0F : 0.0F;
            hoverProgress[i] += (target - hoverProgress[i]) * 0.28F;
            int sectionColor = SECTION_COLORS[i];
            int background = selected
                    ? lerpColor(SELECTED_COLOR, withAlpha(sectionColor, 0x35), hoverProgress[i])
                    : lerpColor(SIDEBAR_COLOR, withAlpha(sectionColor, 0x48), hoverProgress[i]);
            graphics.fill(navX, rowY, navX + navWidth, rowY + NAV_ROW_HEIGHT - 3, background);

            if (selected || hoverProgress[i] > 0.03F) {
                int glow = lerpColor(0x00000000, sectionColor, hoverProgress[i]);
                graphics.fill(navX, rowY + 4, navX + 3, rowY + NAV_ROW_HEIGHT - 7, glow);
            }

            if (pressedSection == i && System.currentTimeMillis() - pressStartedAt < 160L) {
                graphics.fill(navX, rowY, navX + navWidth, rowY + NAV_ROW_HEIGHT - 3,
                        withAlpha(sectionColor, 0x55));
            }

            int color = selected || hovered ? TEXT_COLOR : MUTED_COLOR;
            graphics.drawString(font, SECTIONS.get(i).title(), navX + 10, rowY + 8, color);
        }
    }

    private void renderBalanceOverview(GuiGraphics graphics, int x, int y, int right) {
        int cardBottom = Math.min(y + 126, top + panelHeight - 48);
        graphics.fill(x, y, right, cardBottom, 0xFF292D34);
        drawBorder(graphics, x, y, right, cardBottom, 0xFF626A75);
        graphics.fill(x, y, x + 3, cardBottom, SECTION_COLORS[0]);
        graphics.drawString(font, "ТЕКУЩИЙ БАЛАНС", x + 18, y + 16, MUTED_COLOR);

        switch (EconomyClientState.status()) {
            case READY -> {
                BigDecimal balance = EconomyClientState.balance();
                String pattern = EconomyClientState.decimalPlaces() == 0
                        ? "#,##0"
                        : "#,##0." + "0".repeat(EconomyClientState.decimalPlaces());
                DecimalFormat format = new DecimalFormat(pattern,
                        DecimalFormatSymbols.getInstance(Locale.US));
                graphics.drawString(font, format.format(balance),
                        x + 18, y + 42, TEXT_COLOR);
                graphics.drawString(font,
                        EconomyClientState.currencySymbol() + "  "
                                + CurrencyFormatter.formatName(balance, EconomyClientState.currencyName()),
                        x + 18, y + 66, ACCENT_COLOR);
                graphics.drawString(font, "Данные синхронизированы с сервером Paper",
                        x + 18, y + 99, MUTED_COLOR);
            }
            case LOADING -> {
                graphics.drawString(font, "Загрузка баланса...",
                        x + 18, y + 44, TEXT_COLOR);
                graphics.drawString(font, "Ожидаем ответ сервера MinePolis",
                        x + 18, y + 76, MUTED_COLOR);
            }
            case ERROR -> {
                graphics.drawString(font, "Баланс временно недоступен",
                        x + 18, y + 44, 0xFFFF7777);
                graphics.drawString(font, "Код ошибки: " + EconomyClientState.errorCode(),
                        x + 18, y + 76, MUTED_COLOR);
            }
            case IDLE -> graphics.drawString(font, "Ожидание запроса...",
                    x + 18, y + 44, MUTED_COLOR);
        }

        int infoY = cardBottom + 18;
        if (infoY + 54 < top + panelHeight - 42) {
            graphics.drawString(font, "ВАШ АККАУНТ", x + 2, infoY, MUTED_COLOR);
            graphics.drawString(font, "Баланс хранится на сервере и обновляется после операций.",
                    x + 2, infoY + 18, TEXT_COLOR);
            graphics.drawString(font, "Клиент не может самостоятельно начислять или списывать средства.",
                    x + 2, infoY + 36, MUTED_COLOR);
        }
    }

    private void renderSectionPlaceholder(
            GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = Math.min(y + 126, bottom - 48);
        graphics.fill(x, y, right, cardBottom, 0xFF292D34);
        drawBorder(graphics, x, y, right, cardBottom, 0xFF626A75);
        graphics.drawString(font, "РАЗДЕЛ СОХРАНЁН В НАВИГАЦИИ",
                x + 18, y + 20, ACCENT_COLOR);
        graphics.drawString(font, "Функциональность будет подключена к серверным данным.",
                x + 18, y + 47, TEXT_COLOR);
        graphics.drawString(font, "Пока здесь нет фиктивных балансов, предметов или маршрутов.",
                x + 18, y + 72, MUTED_COLOR);

        if (activeSection == 7) {
            graphics.drawString(font, "СХЕМА МЕТРО",
                    x + 18, y + 101, TEXT_COLOR);
        }
    }

    private void drawHeaderControl(GuiGraphics graphics, int mouseX, int mouseY,
                                   int x, int y, String label, boolean refresh) {
        boolean hovered = mouseX >= x && mouseX < x + 22 && mouseY >= y && mouseY < y + 22;
        int accent = refresh ? 0xFF65D6A0 : 0xFFFF8585;
        graphics.fill(x, y, x + 22, y + 22,
                hovered ? withAlpha(accent, 0x55) : 0xFF383D45);
        drawBorder(graphics, x, y, x + 22, y + 22,
                hovered ? accent : 0xFF777E88);
        graphics.drawCenteredString(font, label, x + 11, y + 7,
                hovered ? accent : TEXT_COLOR);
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

    private static void drawBorder(GuiGraphics graphics, int left, int top,
                                   int right, int bottom, int color) {
        graphics.fill(left, top, right, top + 1, color);
        graphics.fill(left, bottom - 1, right, bottom, color);
        graphics.fill(left, top, left + 1, bottom, color);
        graphics.fill(right - 1, top, right, bottom, color);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int right = left + panelWidth;
            if (mouseY >= top + 14 && mouseY < top + 36) {
                if (mouseX >= right - 66 && mouseX < right - 44) {
                    EconomyClientNetwork.requestBalance();
                    return true;
                }
                if (mouseX >= right - 36 && mouseX < right - 14) {
                    onClose();
                    return true;
                }
            }

            int navX = left + 10;
            int navY = top + 64;
            int navWidth = SIDEBAR_WIDTH - 20;

            if (mouseX >= navX && mouseX < navX + navWidth) {
                int index = (int) ((mouseY - navY) / NAV_ROW_HEIGHT);
                if (mouseY >= navY && index >= 0 && index < SECTIONS.size()
                        && mouseY < navY + index * NAV_ROW_HEIGHT + NAV_ROW_HEIGHT - 3) {
                    activeSection = index;
                    pressedSection = index;
                    pressStartedAt = System.currentTimeMillis();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Section(String title, String description, String group) {
    }
}

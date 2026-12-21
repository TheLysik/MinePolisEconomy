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

    private static final int PANEL_COLOR = 0xFF050505;
    private static final int HEADER_COLOR = 0xFF000000;
    private static final int SIDEBAR_COLOR = 0xFF080808;
    private static final int ACCENT_COLOR = 0xFF9BCBFF;
    private static final int TEXT_COLOR = 0xFFF4F5F7;
    private static final int MUTED_COLOR = 0xFFB0B5BE;
        private static final int BORDER_COLOR = 0xFF777E88;
    private static final int[] SECTION_COLORS = {
            0xFF65D6A0, 0xFF73B7FF, 0xFFFFC96B, 0xFFB99AFF, 0xFF65D6A0,
            0xFFEE91C5, 0xFF73B7FF, 0xFFFFC96B, 0xFFB99AFF
    };
    private static final int SIDEBAR_WIDTH = 164;
    private static final int NAV_ROW_HEIGHT = 27;
    private static final int CORNER_RADIUS = 28;
    private static final float ANIMATION_STEP = 0.10F;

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
    private float animationProgress;
    private float previousAnimationProgress;
    private boolean closing;

    public EconomyScreen() {
        super(Component.literal("MinePolis"));
    }

    @Override
    protected void init() {
        EconomyClientNetwork.requestBalance();

        panelWidth = Math.min(660, width - 48);
        panelHeight = Math.min(360, height - 48);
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

        float progress = previousAnimationProgress
                + (animationProgress - previousAnimationProgress) * partialTick;
        float eased = smoothStep(progress);
        float scale = 0.015F + 0.985F * eased;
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
        drawRoundedRect(graphics, left + 1, top + 1, right - 1, top + 44,
                CORNER_RADIUS - 1, HEADER_COLOR);
        graphics.fill(left + 1, top + 44, left + SIDEBAR_WIDTH, bottom - 24, SIDEBAR_COLOR);
        graphics.fill(left + SIDEBAR_WIDTH, top + 44,
                left + SIDEBAR_WIDTH + 1, bottom - 24, 0xFF555555);
        drawHeaderControl(graphics, mouseX, mouseY, right - 58, top + 11, "↻", true);
        drawHeaderControl(graphics, mouseX, mouseY, right - 32, top + 11, "×", false);

        graphics.drawString(font, "MINEPOLIS", left + 16, top + 10, TEXT_COLOR);
        graphics.drawString(font, "ГОРОДСКАЯ СИСТЕМА", left + 16, top + 26, ACCENT_COLOR);
        graphics.drawString(font, "ЕДИНЫЙ ПОРТАЛ ГОРОДА", contentX, top + 17, MUTED_COLOR);

        renderNavigation(graphics, mouseX, mouseY);

        Section section = SECTIONS.get(activeSection);
        int contentY = top + 65;
        graphics.drawString(font, section.group(), contentX, contentY - 10, ACCENT_COLOR);
        graphics.drawString(font, section.title(), contentX, contentY + 4, TEXT_COLOR);
        graphics.drawString(font, section.description(), contentX, contentY + 21, MUTED_COLOR);

        if (activeSection == 0) {
            renderBalanceOverview(graphics, contentX, contentY + 46, contentRight);
        } else {
            renderSectionPlaceholder(graphics, contentX, contentY + 46, contentRight, bottom);
        }

        graphics.drawString(font, "M  —  ЗАКРЫТЬ", left + 16, bottom - 16, MUTED_COLOR);

        super.render(graphics,
                (int) (width / 2.0 + (mouseX - width / 2.0) / scale),
                (int) (height / 2.0 + (mouseY - height / 2.0) / scale), partialTick);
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
            graphics.drawString(font, SECTIONS.get(i).title(), navX + 10, rowY + 8, color);
        }
    }

    private void renderBalanceOverview(GuiGraphics graphics, int x, int y, int right) {
        int cardBottom = Math.min(y + 104, top + panelHeight - 38);
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFF626A75);
        graphics.fill(x, y, x + 3, cardBottom, SECTION_COLORS[0]);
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

    }

    private void renderSectionPlaceholder(
            GuiGraphics graphics, int x, int y, int right, int bottom) {
        int cardBottom = Math.min(y + 104, bottom - 38);
        graphics.fill(x, y, right, cardBottom, 0xFF050505);
        drawBorder(graphics, x, y, right, cardBottom, 0xFF626A75);
        graphics.drawString(font, "СКОРО",
                x + 14, y + 18, ACCENT_COLOR);
        graphics.drawString(font, "Этот раздел готовится к запуску.",
                x + 14, y + 42, TEXT_COLOR);

        if (activeSection == 7) {
            graphics.drawString(font, "СХЕМА МЕТРО",
                    x + 14, y + 78, TEXT_COLOR);
        }
    }

    private void drawHeaderControl(GuiGraphics graphics, int mouseX, int mouseY,
                                   int x, int y, String label, boolean refresh) {
        boolean hovered = mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20;
        int accent = refresh ? 0xFF65D6A0 : 0xFFFF8585;
        graphics.fill(x, y, x + 20, y + 20, 0xFF050505);
        drawBorder(graphics, x, y, x + 20, y + 20, 0xFF777777);
        graphics.drawCenteredString(font, label, x + 10, y + 6,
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

    private static float smoothStep(float value) {
        float t = Math.max(0.0F, Math.min(1.0F, value));
        return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
    }

    private static void drawRoundedRect(GuiGraphics graphics, int left, int top,
                                        int right, int bottom, int radius, int color) {
        int safeRadius = Math.min(radius, Math.min((right - left) / 2, (bottom - top) / 2));
        for (int y = top; y < bottom; y++) {
            int edgeDistance = Math.min(y - top, bottom - 1 - y);
            int inset = 0;
            if (edgeDistance < safeRadius) {
                double curveY = safeRadius - edgeDistance - 0.5D;
                inset = safeRadius - (int) Math.floor(
                        Math.sqrt((double) safeRadius * safeRadius - curveY * curveY));
            }
            graphics.fill(left + inset, y, right - inset, y + 1, color);
        }
    }

    private static void drawBorder(GuiGraphics graphics, int left, int top,
                                   int right, int bottom, int color) {
        drawRoundedRect(graphics, left, top, right, bottom, 9, color);
        drawRoundedRect(graphics, left + 1, top + 1, right - 1, bottom - 1, 8, 0xFF050505);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing || animationProgress < 0.999F) {
            return true;
        }
        if (button == 0) {
            float scale = 0.015F + 0.985F * smoothStep(animationProgress);
            mouseX = width / 2.0 + (mouseX - width / 2.0) / scale;
            mouseY = height / 2.0 + (mouseY - height / 2.0) / scale;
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
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void tick() {
        super.tick();
        previousAnimationProgress = animationProgress;
        if (closing) {
            if (animationProgress <= 0.0F) {
                net.minecraft.client.Minecraft.getInstance().setScreen(null);
                return;
            }
            animationProgress = Math.max(0.0F, animationProgress - ANIMATION_STEP);
        } else {
            animationProgress = Math.min(1.0F, animationProgress + ANIMATION_STEP);
        }
    }

    public void requestClose() {
        closing = true;
    }

    @Override
    public void onClose() {
        requestClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_M
                || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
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

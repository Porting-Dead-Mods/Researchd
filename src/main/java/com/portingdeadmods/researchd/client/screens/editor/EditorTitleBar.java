package com.portingdeadmods.researchd.client.screens.editor;

import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.client.ClientResearchIcon;
import com.portingdeadmods.researchd.api.research.ResearchIcon;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PopupWidget;
import com.portingdeadmods.researchd.impl.research.icons.SpriteResearchIcon;
import com.portingdeadmods.researchd.utils.GuiUtils;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class EditorTitleBar {
    public static final int OFFSET_X = 4;

    public static final int OFFSET_Y = 4;
    public static final int HEIGHT = 14;

    public static final SpriteResearchIcon EDIT_PENCIL_ICON =
            new SpriteResearchIcon(Researchd.rl("textures/gui/sprites/edit_pencil_icon.png"), 16, 16);

    private static final int PADDING = 2;
    private static final int GAP = 3;

    private EditorTitleBar() {}

    public static void render(
            GuiGraphics guiGraphics,
            PopupWidget popup,
            Component title,
            @Nullable ResearchIcon icon,
            int mouseX,
            int mouseY,
            float partialTick) {
        Font font = GuiUtils.getFont();
        int barX = popup.getX() + OFFSET_X;
        int barY = popup.getY() + OFFSET_Y;

        int barWidth = popup.getWidth() - OFFSET_X * 2;

        ClientResearchIcon<?> clientIcon = ClientResearchIcon.getClientIcon(icon != null ? icon : EDIT_PENCIL_ICON);
        int iconWidth = clientIcon.width();
        int iconHeight = clientIcon.height();

        int x = barX + PADDING;
        int iconY = barY + (HEIGHT - iconHeight) / 2;
        int iconX = x - 1;

        clientIcon.render(guiGraphics, iconX, iconY, mouseX, mouseY, 1, iconWidth, iconHeight, partialTick);

        x += iconWidth + GAP;

        int textY = barY + (HEIGHT - 8) / 2;
        int textMaxX = barX + barWidth - PADDING;
        if (font.width(title) <= textMaxX - x) {
            guiGraphics.drawString(font, title, x, textY, -1);
        } else {
            guiGraphics.drawScrollingString(font, title, x, textMaxX, textY, -1);
        }
    }
}

package com.portingdeadmods.researchd.client.impl.icons;

import static com.portingdeadmods.researchd.client.screens.research.ResearchScreenWidget.PANEL_HEIGHT;
import static com.portingdeadmods.researchd.client.screens.research.ResearchScreenWidget.PANEL_WIDTH;

import com.mojang.blaze3d.vertex.PoseStack;
import com.portingdeadmods.researchd.api.client.ClientResearchIcon;
import com.portingdeadmods.researchd.impl.research.icons.TextResearchIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public class ClientTextResearchIcon implements ClientResearchIcon<TextResearchIcon> {
    private final TextResearchIcon icon;
    private final Font font;

    public ClientTextResearchIcon(TextResearchIcon icon) {
        this.icon = icon;
        this.font = Minecraft.getInstance().font;
    }

    @Override
    public void render(
            GuiGraphics guiGraphics,
            int panelLeft,
            int panelTop,
            int mouseX,
            int mouseY,
            float scale,
            float partialTicks) {
        if (scale != 1) {
            PoseStack poseStack = guiGraphics.pose();

            poseStack.pushPose();
            {
                poseStack.translate(panelLeft, panelTop, 0);
                poseStack.scale(scale, scale, scale);

                int itemX = (PANEL_WIDTH - 16) / 2; // center item horizontally
                int itemY = (PANEL_HEIGHT - 18) / 2; // center item vertically
                guiGraphics.drawString(this.font, this.icon.text(), itemX, itemY, -1);
            }
            poseStack.popPose();
        } else {
            int x = panelLeft + PANEL_WIDTH / 2;
            int y = panelTop + PANEL_HEIGHT / 2;
            guiGraphics.drawCenteredString(this.font, this.icon.text(), x, y, -1);
        }
    }

    @Override
    public void render(
            GuiGraphics guiGraphics,
            int panelLeft,
            int panelTop,
            int mouseX,
            int mouseY,
            float scale,
            int width,
            int height,
            float partialTicks) {
        int x = panelLeft + width / 2;
        int y = panelTop + height / 2;
        guiGraphics.drawCenteredString(this.font, this.icon.text(), x, y - 2, -1);
    }

    @Override
    public int width() {
        return this.font.width(this.icon.text());
    }

    @Override
    public int height() {
        return this.font.lineHeight;
    }

    @Override
    public TextResearchIcon icon() {
        return icon;
    }
}

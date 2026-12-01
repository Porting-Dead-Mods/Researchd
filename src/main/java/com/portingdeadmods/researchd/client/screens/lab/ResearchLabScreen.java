package com.portingdeadmods.researchd.client.screens.lab;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.portingdeadmods.portingdeadlibs.api.client.screens.PDLAbstractContainerScreen;
import com.portingdeadmods.portingdeadlibs.api.client.screens.widgets.AbstractScroller;
import com.portingdeadmods.portingdeadlibs.client.screens.widgets.EnergyBarWidget;
import com.portingdeadmods.portingdeadlibs.utils.renderers.GuiUtils;
import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.ResearchdApi;
import com.portingdeadmods.researchd.api.research.ResearchInstance;
import com.portingdeadmods.researchd.api.team.ResearchTeam;
import com.portingdeadmods.researchd.client.screens.RdZIndex;
import com.portingdeadmods.researchd.client.screens.research.ResearchScreenWidget;
import com.portingdeadmods.researchd.content.blockentities.ResearchLabControllerBE;
import com.portingdeadmods.researchd.content.menus.ResearchLabMenu;
import com.portingdeadmods.researchd.impl.ResearchProgress;
import com.portingdeadmods.researchd.utils.researches.ResearchHelperClient;
import com.portingdeadmods.researchd.utils.researches.ResearchTeamHelperClient;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

public class ResearchLabScreen extends PDLAbstractContainerScreen<ResearchLabMenu> {
    public static final ResourceLocation BACKGROUND_TEXTURE = Researchd.rl("textures/gui/research_lab.png");
    public static final ResourceLocation RESEARCH_PACK_TEXTURE = Researchd.rl("textures/item/research_pack_empty.png");
    public static final ResourceLocation SLOT_SPRITE = Researchd.rl("slot_with_progress");
    public static final int PROGRESS_COLOR = FastColor.ARGB32.color(0, 225, 100);
    public static final int PROGRESS_BAR_WIDTH = 105;
    public static final int SLOT_WIDTH = 18;
    public static final int SLOT_HEIGHT = 20;
    public static final int SCROLLER_X = 8;
    public static final int SCROLLER_Y = 41;
    public static final int SCROLLER_WIDTH = 7;
    public static final int SCROLLER_HEIGHT = 4;
    // The groove in the background is 160px wide (x 8 to 167), minus the scroller's width
    public static final int SCROLLER_TRACK_LENGTH = 160 - SCROLLER_WIDTH;
    public static final int ENERGY_BAR_X_OFFSET = 4;
    public static final int ENERGY_BAR_Y_OFFSET = 18;

    private AbstractScroller scroller;

    public ResearchLabScreen(ResearchLabMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 198;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = this.imageHeight - 93;
    }

    @Override
    protected void init() {
        super.init();

        if (ResearchLabControllerBE.getEnergyUsage() > 0) {
            this.addRenderableWidget(new EnergyBarWidget(
                    this.leftPos + this.imageWidth + ENERGY_BAR_X_OFFSET,
                    this.topPos + ENERGY_BAR_Y_OFFSET,
                    this.menu.getBlockEntity(),
                    true));
        }

        this.scroller =
                new AbstractScroller(
                        this,
                        this.leftPos + SCROLLER_X,
                        this.topPos + SCROLLER_Y,
                        SCROLLER_WIDTH,
                        SCROLLER_HEIGHT,
                        SCROLLER_TRACK_LENGTH,
                        AbstractScroller.Mode.HORIZONTAL,
                        Researchd.rl("scroller_small_horizontal")) {
                    @Override
                    public int getContentLength() {
                        return SLOT_WIDTH
                                * ResearchHelperClient.getResearchPacks().size();
                    }

                    @Override
                    public int getVisibleContentLength() {
                        // Matches the width of the scissor the pack slots are drawn in
                        return SLOT_WIDTH * 9;
                    }

                    @Override
                    public void onScroll() {
                        updateSlotPositions();
                    }
                };

        this.addRenderableWidget(this.scroller);
        // The new scroller starts at the beginning, so the slots must too, e.g. after the window was resized
        this.updateSlotPositions();
    }

    @Override
    public void render(GuiGraphics pGuiGraphics, int pMouseX, int pMouseY, float pPartialTick) {
        renderBackground(pGuiGraphics, pMouseX, pMouseX, pPartialTick);
        NeoForge.EVENT_BUS.post(new ContainerScreenEvent.Render.Background(this, pGuiGraphics, pMouseX, pMouseY));

        for (Renderable renderable : this.renderables) {
            renderable.render(pGuiGraphics, pMouseX, pMouseY, pPartialTick);
        }

        renderItemsAndSlots(pGuiGraphics, pMouseX, pMouseY, pPartialTick);

        this.scroller.renderWidget(pGuiGraphics, pMouseX, pMouseY, pPartialTick);
        // Foreground
        //        this.drawBars(pGuiGraphics);

        renderTooltip(pGuiGraphics, pMouseX, pMouseY);
    }

    public boolean isHovering(GuiGraphics guiGraphics, Slot slot, double mouseX, double mouseY) {
        return guiGraphics.containsPointInScissor((int) mouseX, (int) mouseY) && this.isHovering(slot, mouseX, mouseY);
    }

    private void renderItemsAndSlots(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        RenderSystem.disableDepthTest();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate((float) this.leftPos, (float) this.topPos, 0.0F);
        this.hoveredSlot = null;

        int startX = this.leftPos + 7;
        int startY = this.topPos + 17;
        guiGraphics.enableScissor(startX, startY, startX + SLOT_WIDTH * 9, startY + this.imageHeight);
        {
            for (int k = 0; k < this.menu.slots.size(); ++k) {
                Slot slot = this.menu.slots.get(k);
                if (slot.isActive()) {
                    this.renderSlot(guiGraphics, slot);
                }

                if (this.isHovering(guiGraphics, slot, mouseX, mouseY) && slot.isActive()) {
                    this.hoveredSlot = slot;
                    this.renderSlotHighlight(guiGraphics, slot, mouseX, mouseY, partialTick);
                }
            }
        }
        guiGraphics.disableScissor();

        this.renderLabels(guiGraphics, mouseX, mouseY);
        NeoForge.EVENT_BUS.post(new ContainerScreenEvent.Render.Foreground(this, guiGraphics, mouseX, mouseY));
        ItemStack itemstack = this.draggingItem.isEmpty() ? this.menu.getCarried() : this.draggingItem;
        if (!itemstack.isEmpty()) {
            int l1 = 8;
            int i2 = this.draggingItem.isEmpty() ? 8 : 16;
            String s = null;
            if (!this.draggingItem.isEmpty() && this.isSplittingStack) {
                itemstack = itemstack.copyWithCount(Mth.ceil((float) itemstack.getCount() / 2.0F));
            } else if (this.isQuickCrafting && this.quickCraftSlots.size() > 1) {
                itemstack = itemstack.copyWithCount(this.quickCraftingRemainder);
                if (itemstack.isEmpty()) {
                    s = ChatFormatting.YELLOW + "0";
                }
            }

            this.renderFloatingItem(guiGraphics, itemstack, mouseX - this.leftPos - 8, mouseY - this.topPos - i2, s);
        }

        if (!this.snapbackItem.isEmpty()) {
            float f = (float) (Util.getMillis() - this.snapbackTime) / 100.0F;
            if (f >= 1.0F) {
                f = 1.0F;
                this.snapbackItem = ItemStack.EMPTY;
            }

            int j2 = this.snapbackEnd.x - this.snapbackStartX;
            int k2 = this.snapbackEnd.y - this.snapbackStartY;
            int j1 = this.snapbackStartX + (int) ((float) j2 * f);
            int k1 = this.snapbackStartY + (int) ((float) k2 * f);
            this.renderFloatingItem(guiGraphics, this.snapbackItem, j1, k1, null);
        }

        guiGraphics.pose().popPose();
        RenderSystem.enableDepthTest();
    }

    @Override
    public void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        super.renderLabels(guiGraphics, mouseX, mouseY);
    }

    @Override
    public @NotNull ResourceLocation getBackgroundTexture() {
        return BACKGROUND_TEXTURE;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, partialTick, mouseX, mouseY);
        //
        //        this.botPos = this.topPos + getYSize();
        //        this.rightPos = this.leftPos + getXSize();
        //
        //        guiGraphics.fill(this.leftPos, this.topPos, this.rightPos, this.botPos, BACKGROUND_COLOR);
        //        //Researchd.debug("Research Lab Screen", "Rendering background at: " + this.leftPos + ":" +
        // this.topPos + " -> " + this.rightPos + ":" + this.botPos);
        //
        //        // Top border
        //        guiGraphics.fill(this.leftPos - BORDER_SIZE, this.topPos - BORDER_SIZE, this.rightPos + BORDER_SIZE,
        // this.topPos, BORDER_COLOR);
        //
        //        // Bottom border
        //        guiGraphics.fill(this.leftPos - BORDER_SIZE, this.botPos, this.rightPos + BORDER_SIZE, this.botPos +
        // BORDER_SIZE, BORDER_COLOR);
        //
        //        // Left border
        //        guiGraphics.fill(this.leftPos - BORDER_SIZE, this.topPos - BORDER_SIZE, this.leftPos, this.botPos +
        // BORDER_SIZE, BORDER_COLOR);
        //
        //        guiGraphics.fill(this.rightPos, this.topPos - BORDER_SIZE, this.rightPos + BORDER_SIZE, this.botPos +
        // BORDER_SIZE, BORDER_COLOR);
        // Right border

        //        for (Point point : this.menu.getSlotPositions()) {
        //            drawPackSlot(guiGraphics, point.x + 1, point.y + 1);
        //        }

        int startX = this.leftPos + 7;
        int startY = this.topPos + 17;
        guiGraphics.enableScissor(startX, startY, startX + 162, startY + SLOT_HEIGHT);
        {
            for (int i = 0; i < this.menu.getResearchPackItems().size(); i++) {
                guiGraphics.blitSprite(
                        SLOT_SPRITE,
                        startX + i * SLOT_WIDTH - this.scroller.getScrollOffset(),
                        startY,
                        SLOT_WIDTH,
                        SLOT_HEIGHT);

                int progress = (int) (this.menu.blockEntity.researchPackUsage.getOrDefault(
                                this.menu.getResearchPacks().get(i), 0f)
                        * 17);
                guiGraphics.fill(
                        startX + 1 + i * SLOT_WIDTH - this.scroller.getScrollOffset(),
                        startY + SLOT_WIDTH,
                        startX + 1 + i * SLOT_WIDTH + progress - this.scroller.getScrollOffset(),
                        startY + SLOT_WIDTH + 1,
                        PROGRESS_COLOR);
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 60f / 255f);
                {
                    guiGraphics.renderFakeItem(
                            this.menu.getResearchPackItems().get(i),
                            startX + i * SLOT_WIDTH + 1 - this.scroller.getScrollOffset(),
                            startY + 1);
                }
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.disableBlend();
            }
        }
        guiGraphics.disableScissor();

        ResearchTeam team = ResearchTeamHelperClient.getTeam();
        if (team == null) return;

        ResearchInstance instance = team.getResearches().get(team.getCurrentResearch());
        if (instance != null) {
            ResearchScreenWidget.renderResearchPanel(
                    guiGraphics, instance, this.leftPos + 123, this.topPos + 51, mouseX, mouseY, 2, false, false);

            if (ResearchScreenWidget.isPanelHovered(this.leftPos + 123, this.topPos + 51, mouseX, mouseY, 2)) {
                PoseStack pose = guiGraphics.pose();

                pose.pushPose();
                {
                    pose.translate(0, 0, RdZIndex.LAB_RESEARCH_TOOLTIP);
                    guiGraphics.renderTooltip(
                            Minecraft.getInstance().font,
                            Component.literal("Open Research in Research Screen"),
                            mouseX,
                            mouseY);
                }
                pose.popPose();
            }
        }

        int x = this.leftPos + 12;
        int y = this.topPos + 72;
        ResearchProgress rp = team.getCurrentProgress();
        float progress = rp == null ? 0f : (rp.getProgress() / rp.getMaxProgress());
        int width = (int) (progress * PROGRESS_BAR_WIDTH);
        guiGraphics.fill(x, y, x + width, y + 6, PROGRESS_COLOR);

        guiGraphics.drawCenteredString(
                Minecraft.getInstance().font,
                String.valueOf((int) (progress * 100)) + '%',
                x + 1 + PROGRESS_BAR_WIDTH / 2,
                y + 9,
                0xF8F8F8);
    }

    private int getContentWidth() {
        return SLOT_WIDTH * ResearchHelperClient.getResearchPacks().size();
    }

    private void drawSlot(GuiGraphics guiGraphics, int x, int y) {}

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (ResearchScreenWidget.isPanelHovered(this.leftPos + 123, this.topPos + 51, (int) mouseX, (int) mouseY, 2)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                ResearchTeam team = ResearchTeamHelperClient.getTeam();
                if (team != null && team.getCurrentResearch() != null) {
                    ResearchdApi.openScreenForResearch(team.getCurrentResearch());
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        // return this.mouseClicked(mouseX, mouseY, 0);
    }

    private void updateSlotPositions() {
        for (int i = 0; i < this.menu.labSlots.size(); i++) {
            this.menu.labSlots.get(i).x = this.menu.labSlotsX.get(i) - this.scroller.getScrollOffset();
        }
    }

    private void drawPackSlot(GuiGraphics guiGraphics, int x, int y) {
        GuiUtils.ShaderChain.create()
                .grayscale()
                .drawTo(
                        guiGraphics,
                        RESEARCH_PACK_TEXTURE,
                        this.getGuiLeft() + x,
                        this.getGuiTop() + y,
                        16,
                        16,
                        GuiUtils.BlendMode.DARKEN);
    }
}

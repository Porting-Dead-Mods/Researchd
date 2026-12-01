/**
 * Backend code for research screen, handles much of the infrastructure
 * for research screens like popups, dropdowns and tooltips. In the future
 * we might abstract this even further and move it to pdl.
 */
package com.portingdeadmods.researchd.client.screens.research;

import com.mojang.blaze3d.vertex.PoseStack;
import com.portingdeadmods.researchd.client.screens.RdZIndex;
import com.portingdeadmods.researchd.client.screens.lib.widgets.ContainerWidget;
import com.portingdeadmods.researchd.client.screens.lib.widgets.DropDownWidget;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PopupWidget;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ArrayListDeque;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractResearchScreen extends Screen {
    /**
     * The tooltip drawn this frame. It is drawn after all popups, so nothing can cover it. Cleared at the start of
     * every frame.
     */
    private static @Nullable PendingTooltip tooltip = null;

    /**
     * Shows a tooltip at the mouse this frame, replacing any other tooltip. Only research screens draw it, see
     * {@link #setTooltipOrRender} for widgets that are also used on other screens
     */
    public static void setTooltip(@Nullable List<Component> lines) {
        tooltip = lines == null
                ? null
                : new PendingTooltip(
                        lines.stream().map(Component::getVisualOrderText).toList(), DefaultTooltipPositioner.INSTANCE);
    }

    public static void setTooltip(Component line) {
        setTooltip(List.of(line));
    }

    /**
     * Uses the global tooltip when a research screen is open, otherwise draws the tooltip right away
     */
    public static void setTooltipOrRender(GuiGraphics guiGraphics, Component line, int mouseX, int mouseY) {
        if (Minecraft.getInstance().screen instanceof AbstractResearchScreen) {
            setTooltip(line);
        } else {
            guiGraphics.renderTooltip(Minecraft.getInstance().font, line, mouseX, mouseY);
        }
    }

    /**
     * Vanilla widget tooltips (set through {@link AbstractWidget#setTooltip}) go through the global tooltip too, so
     * they draw above popups instead of below them
     */
    @Override
    public void setTooltipForNextRenderPass(
            List<FormattedCharSequence> lines, ClientTooltipPositioner positioner, boolean override) {
        if (tooltip == null || override) {
            tooltip = new PendingTooltip(lines, positioner);
        }
    }

    private record PendingTooltip(List<FormattedCharSequence> lines, ClientTooltipPositioner positioner) {}

    protected final List<PopupWidget> popupWidgets;
    protected @Nullable PopupWidget focusedPopupWidget;

    protected @Nullable DropDownWidget<?> dropDownWidget;

    public AbstractResearchScreen(Component title) {
        super(title);

        this.popupWidgets = new ArrayListDeque<>();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        if (!this.popupWidgets.isEmpty()) {
            // Close the focused popup, or the topmost one if focus isn't on an open popup
            PopupWidget toClose = this.focusedPopupWidget != null && this.popupWidgets.contains(this.focusedPopupWidget)
                    ? this.focusedPopupWidget
                    : this.popupWidgets.getLast();
            this.closePopup(toClose);
            return false;
        }
        return true;
    }

    public <W extends PopupWidget> W openPopupCentered(W widget) {
        int x = (this.width - widget.getWidth()) / 2;
        int y = (this.height - widget.getHeight()) / 2;
        widget.setPosition(x, y);

        return this.openPopup(widget);
    }

    public <W extends PopupWidget> W openPopup(W widget) {
        if (!this.popupWidgets.contains(widget)) {
            this.popupWidgets.add(widget);
            widget.open();
        }
        this.setFocused(widget);
        return widget;
    }

    public <W extends PopupWidget> void closePopup(W widget) {
        if (!this.popupWidgets.remove(widget)) return;
        widget.close();

        GuiEventListener focused = this.getFocused();
        boolean focusWasInPopup = focused == widget
                || (focused instanceof AbstractWidget focusedWidget
                        && widget.getWidgets().contains(focusedWidget));
        if (this.focusedPopupWidget == widget || focusWasInPopup) {
            // Hand focus to the popup that is now on top, if any
            this.setFocused(this.popupWidgets.isEmpty() ? null : this.popupWidgets.getLast());
        }
    }

    public boolean isPopupOpen(PopupWidget widget) {
        return this.popupWidgets.contains(widget);
    }

    /**
     * Mouse position handed to everything below the popups while the mouse is over one, so nothing under a popup
     * gets hovered
     */
    private static final int HIDDEN_MOUSE_POS = -10000;

    /**
     * @return whether the mouse is over any open popup, which blocks interacting with what is behind it
     */
    public boolean isPopupAt(double mouseX, double mouseY) {
        for (PopupWidget popupWidget : this.popupWidgets) {
            if (popupWidget.visible && popupWidget.isMouseOver(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    private Optional<GuiEventListener> getPopupChildAt(double mouseX, double mouseY) {
        if (this.focusedPopupWidget != null && this.focusedPopupWidget.isHovered())
            return Optional.of(this.focusedPopupWidget);

        for (PopupWidget popupWidget : this.popupWidgets) {
            for (AbstractWidget widget : popupWidget.getWidgets()) {
                if (widget.isMouseOver(mouseX, mouseY)) {
                    return Optional.of(widget);
                }
            }
        }

        return Optional.empty();
    }

    public void setDropDown(@Nullable DropDownWidget<?> dropDownWidget) {
        this.dropDownWidget = dropDownWidget;
        if (this.dropDownWidget != null) {
            this.dropDownWidget.rebuildOptions();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        super.setFocused(listener);

        if (listener instanceof PopupWidget popupWidget && this.popupWidgets.contains(popupWidget)) {
            this.focusedPopupWidget = popupWidget;

            this.popupWidgets.remove(popupWidget);
            this.popupWidgets.addLast(popupWidget);
        } else if (listener == null) {
            this.focusedPopupWidget = null;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = this.dispatchMouseClicked(mouseX, mouseY, button);
        for (PopupWidget popupWidget : new ArrayList<>(this.popupWidgets)) {
            popupWidget.afterMouseClicked(mouseX, mouseY, button);
        }
        return handled;
    }

    private boolean dispatchMouseClicked(double mouseX, double mouseY, int button) {
        List<PopupWidget> reversed = new ArrayList<>(this.popupWidgets.reversed());
        for (PopupWidget popupWidget : reversed) {
            for (AbstractWidget widget : popupWidget.getWidgets()) {
                if (widget.mouseClicked(mouseX, mouseY, button)) {
                    this.setFocused(widget);
                    if (button == 0) {
                        this.setDragging(true);
                    }

                    return true;
                }
            }
            if (popupWidget.visible
                    && popupWidget.isMouseOver(mouseX, mouseY)
                    && popupWidget.popupClicked(mouseX, mouseY, button)) {
                return true;
            }
        }
        // Clicks on a popup's background must not reach what is behind it
        if (this.isPopupAt(mouseX, mouseY)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.getPopupChildAt(mouseX, mouseY)
                .filter(widget -> widget.mouseScrolled(mouseX, mouseY, scrollX, scrollY))
                .isPresent()) {
            return true;
        }
        if (this.isPopupAt(mouseX, mouseY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // A scroller keeps following the mouse even after the cursor leaves the scroller's bounds
        if (this.isDragging()
                && this.getFocused() instanceof ContainerWidget<?> containerWidget
                && containerWidget.isScrollerDragging()) {
            return containerWidget.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (this.getPopupChildAt(mouseX, mouseY)
                .filter(widget -> widget.mouseDragged(mouseX, mouseY, button, dragX, dragY))
                .isPresent()) {
            return true;
        }
        if (this.isPopupAt(mouseX, mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    protected void renderTooltip(
            GuiGraphics guiGraphics, PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
        poseStack.translate(0, 0, RdZIndex.TOOLTIP);

        if (tooltip != null) {
            guiGraphics.renderTooltip(this.font, tooltip.lines(), tooltip.positioner(), mouseX, mouseY);
        }
    }

    protected abstract void renderContents(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick);

    @Override
    public final void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        tooltip = null;

        // Nothing under a popup should be hovered, so its widgets don't highlight or show tooltips
        boolean popupHovered = this.isPopupAt(mouseX, mouseY);
        int contentMouseX = popupHovered ? HIDDEN_MOUSE_POS : mouseX;
        int contentMouseY = popupHovered ? HIDDEN_MOUSE_POS : mouseY;

        super.render(guiGraphics, contentMouseX, contentMouseY, partialTick);

        this.renderContents(guiGraphics, contentMouseX, contentMouseY, partialTick);

        PoseStack poseStack = guiGraphics.pose();

        poseStack.pushPose();
        {
            poseStack.translate(0, 0, RdZIndex.POPUP_BASE);
            for (PopupWidget popupWidget : this.popupWidgets) {
                poseStack.translate(0, 0, RdZIndex.POPUP_STEP);

                popupWidget.render(guiGraphics, mouseX, mouseY, partialTick);

                for (AbstractWidget widget : popupWidget.getWidgets()) {
                    widget.render(guiGraphics, mouseX, mouseY, partialTick);
                }
            }

            this.renderTooltip(guiGraphics, poseStack, mouseX, mouseY, partialTick);
        }
        poseStack.popPose();
    }
}

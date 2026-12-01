package com.portingdeadmods.researchd.client.screens.research.widgets.popups;

import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.client.screens.lib.layout.WidgetHeaderAndFooterLayout;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PopupWidget;
import com.portingdeadmods.researchd.client.screens.research.ResearchScreen;
import com.portingdeadmods.researchd.client.screens.research.graph.GraphLayoutManager;
import com.portingdeadmods.researchd.utils.GuiUtils;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import org.jetbrains.annotations.NotNull;

/**
 * Opened from the settings button in the bottom right corner of the research screen
 */
public class SettingsPopupWidget extends PopupWidget {
    public static final ResourceLocation SPRITE = Researchd.rl("widget/settings_popup");
    public static final int WIDTH = 176;
    public static final int HEIGHT = 176;
    // Heights of the title strip, the inset panel and the strip below it in the sprite
    private static final int HEADING_Y = 4;
    private static final int HEADING_HEIGHT = 16;
    private static final int HEADER_HEIGHT = HEADING_Y + HEADING_HEIGHT;
    /** The line drawn below the heading */
    private static final int HEADING_LINE_HEIGHT = 2;

    private static final int CONTENTS_PADDING_TOP = 4;
    private static final int DONE_BUTTON_HEIGHT = 16;
    /** Space below the done button. The footer is exactly the button plus this gap, so nothing gets centered */
    private static final int DONE_BUTTON_BOTTOM_GAP = 5;

    private static final int FOOTER_HEIGHT = DONE_BUTTON_HEIGHT + DONE_BUTTON_BOTTOM_GAP;

    // TODO: Dark mode is not implemented yet, this toggle only remembers its state
    private static boolean darkMode = false;

    private final WidgetHeaderAndFooterLayout layout;
    private final ResearchScreen screen;

    public SettingsPopupWidget(ResearchScreen screen) {
        super(0, 0, WIDTH, HEIGHT, true, CommonComponents.EMPTY);
        this.screen = screen;

        this.layout = new WidgetHeaderAndFooterLayout(
                this.width, HEADER_HEIGHT, HEIGHT - HEADER_HEIGHT - FOOTER_HEIGHT, FOOTER_HEIGHT);
        this.layout.withHeader(header -> {
            // The heading strip in the sprite starts at y 4 and is 16 tall, the text is centered vertically in it.
            // Together this fills the whole header, so the header doesn't shift it
            header.defaultCellSetting().paddingTop(HEADING_Y);
            Component title = Component.literal("Settings");
            header.addChild(
                    new StringWidget(GuiUtils.getFont().width(title), HEADING_HEIGHT, title, GuiUtils.getFont()),
                    LayoutSettings::alignHorizontallyCenter);
        });

        // The settings start right below the heading's 2px bottom line, with some padding
        this.layout.setContentsAlignY(0);
        this.layout.withContents(contents -> {
            contents.spacing(4);
            contents.addChild(
                    Checkbox.builder(Component.literal("Separate Lines"), GuiUtils.getFont())
                            .selected(GraphLayoutManager.separateLines)
                            .tooltip(Tooltip.create(Component.literal(
                                    "Give every research its own line to its parent instead of sharing one")))
                            .onValueChange((checkbox, selected) -> this.screen.setSeparateLines(selected))
                            .build(),
                    // Only the first setting is pushed down, below the heading's line
                    settings -> settings.paddingTop(HEADING_LINE_HEIGHT + CONTENTS_PADDING_TOP));
            contents.addChild(Checkbox.builder(Component.literal("Dark Mode"), GuiUtils.getFont())
                    .selected(darkMode)
                    .tooltip(Tooltip.create(Component.literal("Not implemented yet")))
                    .onValueChange((checkbox, selected) -> darkMode = selected)
                    .build());
            contents.addChild(
                    Button.builder(Component.literal("Mod Config..."), this::onModConfigPressed)
                            .size(128, 16)
                            .build(),
                    LayoutSettings::alignHorizontallyCenter);
        });

        this.layout.withFooter(footer -> {
            footer.defaultCellSetting().paddingBottom(DONE_BUTTON_BOTTOM_GAP);
            footer.addChild(
                    Button.builder(CommonComponents.GUI_DONE, button -> this.screen.closePopup(this))
                            .size(128, DONE_BUTTON_HEIGHT)
                            .build(),
                    s -> s.alignHorizontallyCenter().alignVerticallyBottom());
        });

        this.layout.arrangeElements();
        this.layout.visitWidgets(this::addRenderableWidget);
    }

    public static boolean isDarkMode() {
        return darkMode;
    }

    private void onModConfigPressed(Button button) {
        ModList.get().getModContainerById(Researchd.MODID).ifPresent(container -> Minecraft.getInstance()
                .setScreen(new ConfigurationScreen(container, this.screen)));
    }

    @Override
    public @NotNull WidgetHeaderAndFooterLayout getLayout() {
        return this.layout;
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.blitSprite(SPRITE, this.getX(), this.getY(), this.getWidth(), this.getHeight());

        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void visitWidgets(Consumer<AbstractWidget> consumer) {
        super.visitWidgets(consumer);

        this.layout.visitWidgets(consumer);
    }
}

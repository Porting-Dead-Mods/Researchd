package com.portingdeadmods.researchd.client.screens.editor.widgets.popups;

import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.editmode.EditModeSettings;
import com.portingdeadmods.researchd.api.editmode.PackLocation;
import com.portingdeadmods.researchd.client.screens.editor.widgets.SelectPackSearchBarWidget;
import com.portingdeadmods.researchd.client.screens.lib.layout.WidgetHeaderAndFooterLayout;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PopupWidget;
import com.portingdeadmods.researchd.client.screens.research.ResearchScreen;
import com.portingdeadmods.researchd.utils.GuiUtils;
import com.portingdeadmods.researchd.utils.researches.ResearchEditorHelperClient;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class SelectPackPopupWidget extends PopupWidget {
    public static final ResourceLocation SPRITE = Researchd.rl("widget/editor_popup");
    public static final WidgetSprites EDITOR_BUTTON_SPRITES = new WidgetSprites(
            Researchd.rl("editor_button"),
            Researchd.rl("editor_button_disabled"),
            Researchd.rl("editor_button_highlighted"));
    public static final String INTRODUCTION_TEXT =
            "To start creating Researches and Research Packs, you need to first select or create a data- and resource pack where everything will be stored to";
    private static final Component MISSING_PACKS_TOOLTIP = Component.literal("Both Paths need to be filled in");

    private final WidgetHeaderAndFooterLayout layout;
    private final ResearchScreen screen;
    private Button startEditingButton;
    private SelectPackSearchBarWidget selectResourcePackWidget;
    private SelectPackSearchBarWidget selectDatapackWidget;

    public SelectPackPopupWidget(ResearchScreen screen) {
        this(0, 0, screen);
    }

    public SelectPackPopupWidget(int x, int y, ResearchScreen screen) {
        super(x, y, 256, 192, true, CommonComponents.EMPTY);
        this.screen = screen;

        EditModeSettings settings = ResearchEditorHelperClient.getEditModeSettings();

        boolean canStartEditing = settings.currentDatapack() != null && settings.currentResourcePack() != null;

        this.layout = new WidgetHeaderAndFooterLayout(this.width, 15, 155, 22);
        this.layout.withHeader(header -> {
            header.defaultCellSetting().paddingTop(1);
            header.addChild(
                    new StringWidget(Component.literal("Select or Create Pack"), GuiUtils.getFont()),
                    LayoutSettings::alignHorizontallyCenter);
        });

        this.layout.withContents(contents -> {
            contents.spacing(2);
            Font font = GuiUtils.getFont();
            MultiLineTextWidget introductionTextWidget = contents.addChild(new MultiLineTextWidget(
                    Component.literal(INTRODUCTION_TEXT).withStyle(ChatFormatting.WHITE), font));
            introductionTextWidget.setMaxWidth(192);
            introductionTextWidget.setMaxRows(5);
            contents.addChild(new SpacerElement(0, 4));
            contents.addChild(
                    Button.builder(Component.literal("Create new project"), this::onCreateNewProjectPressed)
                            .size(128, 16)
                            .build(),
                    LayoutSettings::alignHorizontallyCenter);
            contents.addChild(new SpacerElement(0, 4));
            contents.addChild(
                    new StringWidget(Component.literal("Datapack:").withStyle(ChatFormatting.WHITE), font),
                    LayoutSettings::alignHorizontallyCenter);
            @Nullable PackLocation datapack =
                    ResearchEditorHelperClient.getEditModeSettings().currentDatapack();
            this.selectDatapackWidget = contents.addChild(
                    new SelectPackSearchBarWidget(datapack, PackType.SERVER_DATA, create_btn -> {
                        this.screen.openPopupCentered(new CreatePackPopupWidget(this.screen, PackType.SERVER_DATA));
                    }),
                    LayoutSettings::alignHorizontallyCenter);
            contents.addChild(
                    new StringWidget(Component.literal("Resource Pack:").withStyle(ChatFormatting.WHITE), font),
                    LayoutSettings::alignHorizontallyCenter);
            this.selectResourcePackWidget = contents.addChild(
                    new SelectPackSearchBarWidget(
                            ResearchEditorHelperClient.getEditModeSettings().currentResourcePack(),
                            PackType.CLIENT_RESOURCES,
                            create_btn -> {
                                this.screen.openPopupCentered(
                                        new CreatePackPopupWidget(this.screen, PackType.CLIENT_RESOURCES));
                            }),
                    LayoutSettings::alignHorizontallyCenter);
        });

        this.layout.withFooter(footer -> {
            footer.defaultCellSetting().paddingBottom(20);
            this.startEditingButton = footer.addChild(
                    Button.builder(Component.literal("Start Editing"), this::onStartEditingPressed)
                            .tooltip(canStartEditing ? null : Tooltip.create(MISSING_PACKS_TOOLTIP))
                            .size(128, 17)
                            .build(),
                    s -> s.alignHorizontallyCenter().alignVerticallyBottom());
            this.startEditingButton.active = canStartEditing;
        });

        this.layout.arrangeElements();
        this.layout.visitWidgets(this::addRenderableWidget);
    }

    @Override
    public Iterable<? extends LayoutElement> getElements() {
        return super.getElements();
    }

    @Override
    public WidgetHeaderAndFooterLayout getLayout() {
        return layout;
    }

    private void onCreateNewProjectPressed(Button button) {
        this.screen.openPopupCentered(new CreatePackPopupWidget(this.screen, PackType.SERVER_DATA));
    }

    private void onStartEditingPressed(Button button) {
        this.screen.closePopup(this);
        this.screen.setFocused(null);
        this.screen.setEditorOpen(false);
    }

    @Override
    protected void onClose() {
        super.onClose();

        this.screen.setEditorOpen(false);
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.blitSprite(SPRITE, this.getX(), this.getY(), this.getWidth(), this.getHeight());

        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);

        this.selectDatapackWidget.updateSelectedPack(
                ResearchEditorHelperClient.getEditModeSettings().currentDatapack());
        this.selectResourcePackWidget.updateSelectedPack(
                ResearchEditorHelperClient.getEditModeSettings().currentResourcePack());

        if (this.selectResourcePackWidget.hasPack() && this.selectDatapackWidget.hasPack()) {
            this.startEditingButton.active = true;
            this.startEditingButton.setTooltip(null);
        } else {
            this.startEditingButton.setTooltip(Tooltip.create(MISSING_PACKS_TOOLTIP));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public void afterMouseClicked(double mouseX, double mouseY, int button) {
        this.selectDatapackWidget.closeDropDownIfNotToggled(mouseX, mouseY);
        this.selectResourcePackWidget.closeDropDownIfNotToggled(mouseX, mouseY);
    }

    @Override
    public void setX(int x) {
        super.setX(x);
        this.layout.setX(x);
        this.layout.arrangeElements();
    }

    @Override
    public void setY(int y) {
        super.setY(y);
        this.layout.setY(y);
        this.layout.arrangeElements();
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {}

    @Override
    public void visitWidgets(@NotNull Consumer<AbstractWidget> consumer) {
        super.visitWidgets(consumer);

        this.layout.visitWidgets(consumer);
    }
}

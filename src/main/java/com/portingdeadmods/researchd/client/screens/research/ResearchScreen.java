package com.portingdeadmods.researchd.client.screens.research;

import com.mojang.blaze3d.vertex.PoseStack;
import com.portingdeadmods.portingdeadlibs.utils.UniqueArray;
import com.portingdeadmods.portingdeadlibs.utils.renderers.GuiUtils;
import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.ResearchdApi;
import com.portingdeadmods.researchd.api.client.ClientResearchIcon;
import com.portingdeadmods.researchd.api.client.ResearchGraph;
import com.portingdeadmods.researchd.api.client.TechList;
import com.portingdeadmods.researchd.api.research.Research;
import com.portingdeadmods.researchd.api.research.ResearchInstance;
import com.portingdeadmods.researchd.api.research.ResearchManager;
import com.portingdeadmods.researchd.api.research.ResearchPage;
import com.portingdeadmods.researchd.client.cache.ResearchGraphCache;
import com.portingdeadmods.researchd.client.screens.RdZIndex;
import com.portingdeadmods.researchd.client.screens.editor.widgets.EditorSideBarWidget;
import com.portingdeadmods.researchd.client.screens.editor.widgets.dropdowns.GraphDropDownWidget;
import com.portingdeadmods.researchd.client.screens.editor.widgets.popups.SelectPackPopupWidget;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PDLImageButton;
import com.portingdeadmods.researchd.client.screens.lib.widgets.PopupWidget;
import com.portingdeadmods.researchd.client.screens.research.graph.GraphLayoutManager;
import com.portingdeadmods.researchd.client.screens.research.graph.ResearchNode;
import com.portingdeadmods.researchd.client.screens.research.widgets.*;
import com.portingdeadmods.researchd.client.screens.research.widgets.popups.SettingsPopupWidget;
import com.portingdeadmods.researchd.translations.ResearchdTranslations;
import com.portingdeadmods.researchd.utils.researches.ResearchEditorHelperClient;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public class ResearchScreen extends AbstractResearchScreen {
    public static final ResourceLocation TOP_RIGHT_EDGE =
            Researchd.rl("textures/gui/research_screen/edges/top_right.png");
    public static final ResourceLocation BOTTOM_RIGHT_EDGE =
            Researchd.rl("textures/gui/research_screen/edges/bottom_right.png");
    public static final ResourceLocation TOP_BAR = Researchd.rl("textures/gui/research_screen/bars/top.png");
    public static final ResourceLocation BOTTOM_BAR = Researchd.rl("textures/gui/research_screen/bars/bottom.png");
    public static final ResourceLocation RIGHT_BAR = Researchd.rl("textures/gui/research_screen/bars/right.png");
    public static final ResourceLocation SETTINGS_BUTTON_CORNER =
            Researchd.rl("textures/gui/research_screen/settings_button_corner.png");
    public static final ResourceLocation EDITOR_BUTTON_CORNER =
            Researchd.rl("textures/gui/research_screen/editor_button_corner.png");

    public static final WidgetSprites EDITOR_BUTTON_SPRITES =
            new WidgetSprites(Researchd.rl("editor_open_button"), Researchd.rl("editor_open_button_highlighted"));
    public static final WidgetSprites SETTINGS_BUTTON_SPRITES = new WidgetSprites(
            Researchd.rl("corner_settings_button"), Researchd.rl("corner_settings_button_highlighted"));

    public static final ResourceLocation RESEARCH_PAGES_LIST_BACKGROUND =
            Researchd.rl("textures/gui/research_screen/research_pages_list.png");

    // Singleton since whole client is a singleton
    public static final Map<ResourceLocation, ClientResearchIcon<?>> CLIENT_ICONS = new HashMap<>();

    private TechListWidget techListWidget;
    private ResearchQueueWidget researchQueueWidget;
    private ResearchGraphWidget researchGraphWidget;
    private SelectedResearchWidget selectedResearchWidget;
    private EditorSideBarWidget editorSideBarWidget;
    private PDLImageButton openEditorButton;
    private PDLImageButton settingsButton;
    private @Nullable SettingsPopupWidget settingsPopupWidget;
    private PDLImageButton editResearchButton;
    private ResearchPagesList researchPagesList;
    // TEMPORARY, for debugging the graph layout
    private Button layoutDebugButton;

    private boolean editorOpen;
    private boolean editorMode;
    public SelectPackPopupWidget selectPackPopupWidget;

    public ResearchScreen() {
        super(ResearchdTranslations.component(ResearchdTranslations.Research.SCREEN_TITLE));
    }

    @Override
    protected void init() {
        this.editorMode = Minecraft.getInstance().player.isCreative();

        // TECH LIST
        this.techListWidget = new TechListWidget(this, 0, 109, 7);

        // QUEUE
        this.researchQueueWidget = new ResearchQueueWidget(this, 0, 0);

        // THIS NEEDS TO BE BEFORE THE GRAPH
        this.selectedResearchWidget = new SelectedResearchWidget(
                this, 0, 40, SelectedResearchWidget.BACKGROUND_WIDTH, SelectedResearchWidget.BACKGROUND_HEIGHT);

        // RESEARCH PAGES LIST
        int x = 174;
        this.researchPagesList = new ResearchPagesList(this, x, 8);

        // GRAPH
        this.researchGraphWidget = new ResearchGraphWidget(this, x + 13, 8, 300 - 13, 253 - 16);

        this.editorSideBarWidget = new EditorSideBarWidget(this.width - 174, 0);
        this.editorSideBarWidget.visible = false;

        // Bottom right corner: just the settings button, or the editor button with the settings button below it
        if (this.editorModeActive()) {
            this.openEditorButton = this.addWidget(PDLImageButton.builder(this::openEditor)
                    .pos(this.width - 16 - 8 + 1, this.height - 16 - 8 - 16)
                    .size(16, 16)
                    .sprites(EDITOR_BUTTON_SPRITES)
                    .tooltip(Tooltip.create(Component.literal("Editor")))
                    .build());
        }
        this.settingsButton = this.addWidget(PDLImageButton.builder(this::openSettings)
                .pos(this.width - 16 - 8 + 1, this.height - 16 - 8 + 1)
                .size(16, 16)
                .sprites(SETTINGS_BUTTON_SPRITES)
                .tooltip(Tooltip.create(Component.literal("Settings")))
                .build());

        // TEMPORARY, for debugging the graph layout. Added before the graph so it gets clicks first
        this.layoutDebugButton = this.addWidget(
                Button.builder(layoutDebugLabel(), button -> this.setSeparateLines(!GraphLayoutManager.separateLines))
                        .bounds(x + 13 + 4, this.height - 8 - 16 - 4, 96, 16)
                        .build());

        this.initDefaultState();

        // This needs to be first
        this.researchPagesList.visitWidgets(this::addRenderableWidget);

        this.techListWidget.visitWidgets(this::addRenderableWidget);
        this.researchQueueWidget.visitWidgets(this::addRenderableWidget);
        this.selectedResearchWidget.visitWidgets(this::addRenderableWidget);
        this.researchGraphWidget.visitWidgets(this::addRenderableWidget);
        this.editorSideBarWidget.visitWidgets(this::addRenderableWidget);
    }

    public void initDefaultState() {
        this.researchPagesList.refreshPages();

        this.techListWidget.setTechList(TechList.getClientTechList());
        this.techListWidget.getTechList().sortTechList();
        // TODO: Proper sorting of techlist
        UniqueArray<ResearchInstance> entries =
                this.techListWidget.getTechList().entries();
        ResearchInstance firstResearch = !entries.isEmpty() ? entries.getFirst() : null;

        // Anything still pointing at the previous state is dropped, a reload may have removed it
        this.selectedResearchWidget.clearSelectedResearch();

        if (firstResearch == null) {
            this.researchGraphWidget.setGraph(
                    ResearchGraphCache.computeIfAbsentForPage(this.researchPagesList.getSelectedPage()));
        } else {
            this.selectedResearchWidget.setSelectedResearch(firstResearch.getResearch());
            this.researchGraphWidget.setGraph(ResearchGraphCache.computeIfAbsent(firstResearch.getResearch()));
        }
    }

    /**
     * Editing is available to players in creative. Fixed when the screen is initialized, so the editor widgets
     * created in {@link #init()} don't go missing if the game mode changes while the screen is open.
     */
    public boolean editorModeActive() {
        return this.editorMode;
    }

    /**
     * Called when a researchPack page is selected from the ResearchPagesList.
     * Updates the graph to show researches from the selected page.
     */
    public void onResearchPageChanged(ResearchPage page) {
        if (page != null) {
            ResearchGraph graph = ResearchGraphCache.computeIfAbsentForPage(page);
            if (graph != null) {
                this.researchGraphWidget.setGraph(graph);
            }
        }
    }

    /**
     * Switches the graph between one line head per child and lines sharing a head, then lays the graph out again
     */
    public void setSeparateLines(boolean separateLines) {
        GraphLayoutManager.separateLines = separateLines;
        this.layoutDebugButton.setMessage(layoutDebugLabel());
        this.researchGraphWidget.relayout();
    }

    private static Component layoutDebugLabel() {
        return Component.literal(GraphLayoutManager.separateLines ? "Lines: 1 head each" : "Lines: shared");
    }

    private void editSelectedResearch(PDLImageButton button) {}

    private void openSettings(PDLImageButton button) {
        if (this.settingsPopupWidget != null && this.isPopupOpen(this.settingsPopupWidget)) {
            this.closePopup(this.settingsPopupWidget);
        } else {
            this.settingsPopupWidget = this.openPopupCentered(new SettingsPopupWidget(this));
        }
    }

    private void openEditor(PDLImageButton button) {
        if (this.selectPackPopupWidget != null && this.isPopupOpen(this.selectPackPopupWidget)) {
            // closing the popup sets editorOpen to false through its onClose
            this.closePopup(this.selectPackPopupWidget);
        } else {
            this.selectPackPopupWidget = this.openPopupCentered(new SelectPackPopupWidget(this));
            this.editorOpen = true;
        }
    }

    public void setEditorOpen(boolean editorOpen) {
        this.editorOpen = editorOpen;
    }

    public void setSelectedResearch(ResourceKey<Research> research) {
        this.selectedResearchWidget.setSelectedResearch(research);
        this.showGraphForResearch(research);
    }

    public void showGraphForResearch(ResourceKey<Research> research) {
        ResearchManager researchManager = ResearchdApi.getResearchManager();
        if (researchManager != null) {
            this.researchPagesList.setSelectedPage(researchManager.getPageByResearch(research));
        }

        this.researchGraphWidget.setGraph(ResearchGraphCache.computeIfAbsent(research));
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);

        GuiUtils.drawImg(guiGraphics, BOTTOM_RIGHT_EDGE, width - 8, height - 8, 8, 8);
        GuiUtils.drawImg(guiGraphics, TOP_RIGHT_EDGE, width - 8, 0, 8, 8);
        int w = 174;
        guiGraphics.blit(TOP_BAR, w, 0, 0, 0, guiGraphics.guiWidth() - w - 8, 8, 256, 8);
        guiGraphics.blit(BOTTOM_BAR, w, guiGraphics.guiHeight() - 8, 0, 0, guiGraphics.guiWidth() - w - 8, 8, 256, 8);
        guiGraphics.blit(RIGHT_BAR, width - 8, 8, 0, 0, 8, guiGraphics.guiHeight() - 8 - 8, 8, 256);

        guiGraphics.blit(RESEARCH_PAGES_LIST_BACKGROUND, 174, 8, 0, 0, 13, guiGraphics.guiHeight() - 16, 13, 239);
    }

    @Override
    protected void renderTooltip(
            GuiGraphics guiGraphics, PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
        poseStack.translate(0, 0, RdZIndex.TOOLTIP);

        if (this.dropDownWidget instanceof GraphDropDownWidget graphDrowDown && graphDrowDown.isVisible()) {
            graphDrowDown.render(guiGraphics, mouseX, mouseY, partialTick);
        } else {
            super.renderTooltip(guiGraphics, poseStack, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public void renderContents(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int w = 174;
        this.researchGraphWidget.setSize(guiGraphics.guiWidth() - 8 - w, guiGraphics.guiHeight() - 8 * 2);

        boolean popupHovered = false;
        for (PopupWidget widget : this.popupWidgets) {
            popupHovered = widget.isHovered();
            if (popupHovered) break;
        }

        PoseStack poseStack = guiGraphics.pose();

        poseStack.pushPose();
        {
            poseStack.translate(0, 0, RdZIndex.SELECTED_RESEARCH_TOOLTIP);
            this.selectedResearchWidget.renderTooltip(guiGraphics, mouseX, mouseY, partialTick);
        }
        poseStack.popPose();

        if (!popupHovered) {
            this.researchGraphWidget.renderNodeTooltips(guiGraphics, mouseX, mouseY, partialTick);
        }

        this.layoutDebugButton.render(guiGraphics, mouseX, mouseY, partialTick);

        if (this.editorModeActive()) {
            guiGraphics.blit(EDITOR_BUTTON_CORNER, width - 24 - 4, height - 40 - 4 - 1, 0, 0, 24, 40, 24, 40);
            this.openEditorButton.render(guiGraphics, mouseX, mouseY, partialTick);
        } else {
            guiGraphics.blit(SETTINGS_BUTTON_CORNER, width - 24 - 4, height - 24 - 4, 0, 0, 24, 24, 24, 24);
        }
        this.settingsButton.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.editorModeActive() && !this.isPopupAt(mouseX, mouseY)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                    && this.researchGraphWidget.isHovered()
                    && (this.openEditorButton == null || !this.openEditorButton.isHovered())
                    && !this.settingsButton.isHovered()
                    && this.isEditorConfigured()) {
                boolean clickedNode = false;
                ResearchGraph currentGraph = this.researchGraphWidget.getCurrentGraph();
                if (currentGraph != null) {
                    for (ResearchNode node : currentGraph.nodes().values()) {
                        if (node.isHovered()) {
                            this.setDropDown(new GraphDropDownWidget(
                                    node.getInstance().lookup(Minecraft.getInstance().level),
                                    node.getInstance().getResearch().location(),
                                    this,
                                    (int) mouseX,
                                    (int) mouseY));
                            clickedNode = true;
                            break;
                        }
                    }
                }
                if (!clickedNode) {
                    this.setDropDown(new GraphDropDownWidget(this, (int) mouseX, (int) mouseY));
                }
            } else if (this.dropDownWidget != null
                    && this.dropDownWidget.isHovered()
                    && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                this.dropDownWidget.mouseClicked(mouseX, mouseY, button);
            } else {
                this.setDropDown(null);
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        super.onClose();

        // Save graph state on close
        if (this.researchGraphWidget != null) {
            this.researchGraphWidget.onClose();
        }
    }

    private boolean isEditorConfigured() {
        return ResearchEditorHelperClient.getEditModeSettings().isConfigured();
    }

    public ResearchGraphWidget getResearchGraphWidget() {
        return researchGraphWidget;
    }

    public SelectedResearchWidget getSelectedResearchWidget() {
        return selectedResearchWidget;
    }

    public ResearchQueueWidget getResearchQueueWidget() {
        return researchQueueWidget;
    }

    public TechListWidget getTechListWidget() {
        return techListWidget;
    }

    public ResearchPagesList getResearchPagesList() {
        return researchPagesList;
    }

    public TechList getTechList() {
        return this.techListWidget.getTechList();
    }

    public ResearchGraph getResearchGraph() {
        return this.researchGraphWidget.getCurrentGraph();
    }
}

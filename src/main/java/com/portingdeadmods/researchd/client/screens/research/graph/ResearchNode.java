package com.portingdeadmods.researchd.client.screens.research.graph;

import com.portingdeadmods.portingdeadlibs.utils.UniqueArray;
import com.portingdeadmods.researchd.api.client.ResearchGraph;
import com.portingdeadmods.researchd.api.research.ResearchInstance;
import com.portingdeadmods.researchd.api.team.ResearchTeam;
import com.portingdeadmods.researchd.client.screens.research.ResearchScreenWidget;
import com.portingdeadmods.researchd.client.screens.research.graph.lines.ResearchHead;
import com.portingdeadmods.researchd.utils.researches.ResearchTeamHelperClient;
import java.util.Collection;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;

/**
 * Drawable widget for completedResearches <br>
 * For X and Y setting, use {@link #setXExt(int)} and {@link #setYExt(int)} <br>
 * @see ResearchInstance
 */
public class ResearchNode extends AbstractWidget {
    private final UniqueArray<ResearchNode> parents;
    private final UniqueArray<ResearchNode> children;

    private int layer = -1;

    // How many heads the layout gave this node, -1 until it has been laid out
    private int inputCount = -1;
    private int outputCount = -1;

    private ResearchInstance
            instance; // TODO: Figure out why th there's a desync between Graph and TechList. (then remake this final)

    public void fetchInstanceFromTeam() {
        ResearchTeam team = ResearchTeamHelperClient.getTeam();
        if (team == null) return;

        ResearchInstance updatedInstance = team.getResearches().get(this.instance.getResearch());
        if (updatedInstance != null) {
            this.instance = updatedInstance;
        }
    }

    private final UniqueArray<ResearchHead> inputs;
    private final UniqueArray<ResearchHead> outputs;

    private boolean rootNode;
    public ResearchGraph graph;

    public ResearchNode(ResearchInstance instance) {
        super(0, 0, ResearchScreenWidget.PANEL_WIDTH, ResearchScreenWidget.PANEL_HEIGHT, CommonComponents.EMPTY);
        this.instance = instance;

        this.children = new UniqueArray<>();
        this.parents = new UniqueArray<>();

        this.inputs = new UniqueArray<>();
        this.outputs = new UniqueArray<>();
        this.rootNode = false;
    }

    public void setHovered(GuiGraphics guiGraphics, int x, int y, int width, int height, int mouseX, int mouseY) {
        this.isHovered = ResearchScreenWidget.containsPointInScissor(guiGraphics, mouseX, mouseY)
                && mouseX >= x
                && mouseY >= y
                && mouseX < x + width
                && mouseY < y + height;
    }

    public void addChild(ResearchNode child) {
        this.children.addLast(child);
    }

    public void addParent(ResearchNode parent) {
        this.parents.addLast(parent);
    }

    public int getLayer() {
        return layer;
    }

    public void setLayer(int layer) {
        this.layer = layer;
    }

    public UniqueArray<ResearchNode> getChildren() {
        return children;
    }

    public UniqueArray<ResearchNode> getParents() {
        return parents;
    }

    public ResearchInstance getInstance() {
        return instance;
    }

    public UniqueArray<ResearchHead> getInputs() {
        return inputs;
    }

    public UniqueArray<ResearchHead> getOutputs() {
        return outputs;
    }

    /**
     * Sets how many connections enter and leave this node. The layout does not draw every relation of a
     * research (see {@link LayeredLayout}), so this can be less than the number of parents and children.
     */
    public void setHeadCounts(int inputCount, int outputCount) {
        this.inputCount = inputCount;
        this.outputCount = outputCount;
        refreshHeads();
    }

    public void refreshHeads() {
        if (this.inputCount >= 0 && this.outputCount >= 0) {
            this.inputs.clear();
            this.inputs.addAll(ResearchHead.createInputHeads(this, this.inputCount));

            this.outputs.clear();
            this.outputs.addAll(ResearchHead.createOutputHeads(this, this.outputCount));
        } else if (this.graph != null) {
            Collection<ResearchNode> nodes = this.graph.nodes().values();

            this.inputs.clear();
            this.inputs.addAll(ResearchHead.inputsOf(this, nodes));

            this.outputs.clear();
            this.outputs.addAll(ResearchHead.outputsOf(this, nodes));
        }
    }

    public boolean isRootNode() {
        return rootNode;
    }

    public void setRootNode(boolean rootNode) {
        this.rootNode = rootNode;
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float v) {
        // AbstractWidget#render (final) checks the scissor without the pose transform, which breaks when the graph
        // is zoomed, so the hover state is recomputed with the transform applied
        setHovered(guiGraphics, getX(), getY(), getWidth(), getHeight(), mouseX, mouseY);

        ResearchScreenWidget.renderResearchPanel(guiGraphics, instance, getX(), getY(), mouseX, mouseY);
        // FIXME: Can probably be removed
        refreshHeads();

        for (ResearchHead input : inputs) {
            input.render(guiGraphics);
        }
        for (ResearchHead output : outputs) {
            output.render(guiGraphics);
        }
    }

    @Override
    public String toString() {
        return "ResearchNode{" + "next=" + children + '}';
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {}

    /**
     * Extension of {@link #setX(int)} for more logic. Please call this method. <br>
     *
     * @param x1 x coordinate to set
     */
    public void setXExt(int x1) {
        int dx = x1 - getX();
        translate(dx, 0);
    }

    /**
     * Extension of {@link #setY(int)} for more logic. Please call this method. <br>
     *
     * @param y1 y coordinate to set
     */
    public void setYExt(int y1) {
        int dy = y1 - getY();
        translate(0, dy);
    }

    public void translate(int dx, int dy) {
        setX(getX() + dx);
        setY(getY() + dy);

        refreshHeads();
    }
}

package com.portingdeadmods.researchd.client.screens.research.graph;

import com.portingdeadmods.researchd.Researchd;
import com.portingdeadmods.researchd.api.client.ResearchGraph;
import com.portingdeadmods.researchd.api.research.Research;
import java.awt.Point;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.Nullable;

/**
 * Remembers where the most recent graph was dragged to.
 *
 * <p>The layout itself is not stored, it always comes out the same for the same graph. Only the position
 * of the root node is, which is enough to put the graph back where it was.</p>
 */
public class GraphStateManager {
    // Singleton instance
    private static final GraphStateManager INSTANCE = new GraphStateManager();

    // Root node of last graph (for identification purposes) and where it was on screen
    private @Nullable ResourceKey<Research> lastGraphRoot = null;
    private @Nullable Point lastRootPosition = null;
    // Zoom of the graph view, shared by all graphs. Root positions are stored unscaled, so they stay valid
    private float zoom = 1f;

    private GraphStateManager() {}

    public static GraphStateManager getInstance() {
        return INSTANCE;
    }

    /**
     * Save the current graph state when closing the window
     */
    public void saveLastSessionState(ResearchGraph graph) {
        if (graph == null || graph.nodes().isEmpty() || graph.rootNode() == null) {
            Researchd.debug("Graph State Cache", "No graph to save state for");
            return;
        }

        lastGraphRoot = graph.rootNode().getInstance().getResearch();
        lastRootPosition = new Point(graph.rootNode().getX(), graph.rootNode().getY());
        Researchd.debug("Graph State Cache", "Saved last session state for graph: " + lastGraphRoot);
    }

    /**
     * @return where the root node of this graph was when the screen was last closed,
     * or null if a different graph was open back then
     */
    public @Nullable Point getLastRootPosition(ResearchGraph graph) {
        if (graph == null || graph.rootNode() == null || lastGraphRoot == null || lastRootPosition == null) {
            return null;
        }
        if (!graph.rootNode().getInstance().is(lastGraphRoot)) {
            return null;
        }
        return new Point(lastRootPosition);
    }

    public float getZoom() {
        return zoom;
    }

    public void setZoom(float zoom) {
        this.zoom = zoom;
    }

    /**
     * Clear cached state
     */
    public void clearState() {
        lastGraphRoot = null;
        lastRootPosition = null;
    }
}

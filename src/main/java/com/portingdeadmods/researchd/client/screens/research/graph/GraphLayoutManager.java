package com.portingdeadmods.researchd.client.screens.research.graph;

import com.portingdeadmods.researchd.api.client.ResearchGraph;
import com.portingdeadmods.researchd.client.screens.research.ResearchScreenWidget;
import com.portingdeadmods.researchd.client.screens.research.graph.lines.ResearchLine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lays out a {@link ResearchGraph}: positions its nodes and builds the lines between them.
 *
 * <p>The actual work is done by {@link LayeredLayout}, see there for how it works. This class only translates
 * between research nodes and the plain numbers the algorithm works with. Nodes are handed over sorted by their
 * research id, so the layout of a graph does not depend on the order its nodes were created in.</p>
 */
public class GraphLayoutManager {
    // Sizes
    public static final int NODE_WIDTH = ResearchScreenWidget.PANEL_WIDTH; // 20
    public static final int NODE_HEIGHT = ResearchScreenWidget.PANEL_HEIGHT; // 24
    public static final int HORIZONTAL_SPACING = 10;

    /** The root node of a graph is drawn bigger than the others, around the same center */
    public static final float ROOT_NODE_SCALING = 1.75f;

    // Lines passing a layer keep this distance to nodes / to each other
    public static final int LINE_SPACING = 6;
    public static final int TRUNK_SPACING = 4;

    // Vertical layout: gap between layers is HEAD_GAP + channels + HEAD_GAP
    public static final int HEAD_LENGTH = 3;
    public static final int HEAD_GAP = 6; // 3px head stub + 3px padding
    public static final int CHANNEL_SIZE = 3; // 1px line + 2px gap per channel
    public static final int MIN_VERTICAL_GAP = HEAD_GAP * 2 + 2; // minimum gap when 0 channels

    /**
     * TEMPORARY, for debugging: when set, every connection gets a line and a pair of heads of its own instead
     * of all connections of a node sharing one line. Toggled by a button on the research screen.
     */
    public static boolean separateLines = false;

    private static final LayeredLayout.Config CONFIG = new LayeredLayout.Config(
            NODE_WIDTH,
            NODE_HEIGHT,
            HORIZONTAL_SPACING,
            LINE_SPACING,
            TRUNK_SPACING,
            HEAD_LENGTH,
            HEAD_GAP,
            CHANNEL_SIZE,
            MIN_VERTICAL_GAP);

    /**
     * @param lines The lines connecting the nodes, in the same coordinates as the nodes
     */
    public record LayoutResult(List<ResearchLine> lines) {}

    /**
     * Positions the nodes of the graph and returns the lines connecting them.
     */
    public static LayoutResult applyLayout(ResearchGraph graph, int offsetX, int offsetY) {
        if (graph == null || graph.nodes().isEmpty()) {
            return new LayoutResult(List.of());
        }

        List<ResearchNode> nodes = new ArrayList<>(graph.nodes().values());
        nodes.sort(Comparator.comparing(node -> node.getInstance().getResearch().location()));

        Map<ResearchNode, Integer> indexOf = new HashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            indexOf.put(nodes.get(i), i);
        }

        List<int[]> edges = new ArrayList<>();
        int[] padX = new int[nodes.size()];
        int[] padY = new int[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            ResearchNode node = nodes.get(i);
            for (ResearchNode child : node.getChildren()) {
                Integer childIndex = indexOf.get(child);
                if (childIndex != null) edges.add(new int[] {i, childIndex});
            }
            for (ResearchNode parent : node.getParents()) {
                Integer parentIndex = indexOf.get(parent);
                if (parentIndex != null) edges.add(new int[] {parentIndex, i});
            }
            if (node.isRootNode()) {
                padX[i] = (int) Math.ceil(NODE_WIDTH * (ROOT_NODE_SCALING - 1) / 2);
                padY[i] = (int) Math.ceil(NODE_HEIGHT * (ROOT_NODE_SCALING - 1) / 2);
            }
        }

        LayeredLayout.Result result =
                LayeredLayout.compute(CONFIG, !separateLines, nodes.size(), edges.toArray(new int[0][]), padX, padY);

        for (int i = 0; i < nodes.size(); i++) {
            ResearchNode node = nodes.get(i);
            node.setLayer(result.layer()[i]);
            node.setHeadCounts(result.inputs()[i], result.outputs()[i]);
            node.setXExt(offsetX + result.x()[i]);
            node.setYExt(offsetY + result.y()[i]);
        }

        List<ResearchLine> lines = new ArrayList<>(result.segments().size());
        for (LayeredLayout.Segment segment : result.segments()) {
            // Segments include both ends. Vertical lines are drawn without their end points, horizontal ones with
            boolean vertical = segment.x1() == segment.x2();
            int grow = vertical ? 1 : 0;
            lines.add(ResearchLine.start(offsetX + segment.x1(), offsetY + segment.y1() - grow)
                    .then(offsetX + segment.x2(), offsetY + segment.y2() + grow));
        }

        return new LayoutResult(lines);
    }
}

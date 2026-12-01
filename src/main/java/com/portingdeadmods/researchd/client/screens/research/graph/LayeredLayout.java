package com.portingdeadmods.researchd.client.screens.research.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeSet;

/**
 * Layered (Sugiyama-style) layout of a directed acyclic graph, including the routing of its connections.
 *
 * <p>This class knows nothing about researches or rendering. Nodes are plain indices, and the result is a pure
 * function of the input: the same nodes and edges always produce the same layout. Callers are expected to number
 * the nodes in a stable order (e.g. sorted by id), every tie in here is broken by that numbering.</p>
 *
 * <ol>
 *   <li><b>Cleanup</b> - duplicate edges, self loops and cycles are dropped, then the graph is transitively
 *       reduced: an edge A → C is not drawn when C is already reachable from A through other nodes.</li>
 *   <li><b>Layers</b> - longest path from the sources. Nodes that have room below them and more connections
 *       going down than up are then moved next to their children, which shortens the lines.</li>
 *   <li><b>Trunks</b> - all connections leaving a node share one line. Where children are more than one layer
 *       away a chain of invisible "dummy" items carries that line through the layers in between, so long lines
 *       take part in ordering and never run through other nodes. With {@code sharedTrunks} turned off every
 *       connection instead gets a line and a pair of heads of its own.</li>
 *   <li><b>Ordering</b> - barycenter sweeps plus adjacent swaps, keeping the ordering with the fewest crossings.
 *       Nodes with the same neighbours get the same barycenter and therefore end up next to each other.</li>
 *   <li><b>X coordinates</b> - Brandes &amp; Köpf: nodes are stacked into vertical blocks with their median
 *       neighbour, the blocks are compacted in four directions and the results are averaged. This keeps
 *       lines straight and parents centered over their children.</li>
 *   <li><b>Routing</b> - between two layers every trunk gets a horizontal track. Tracks are shared by lines that
 *       do not overlap, and stacked in the order that causes the fewest crossings.</li>
 * </ol>
 */
public final class LayeredLayout {
    /** Horizontal distance between two connection heads of the same node */
    public static final int HEAD_SPACING = 3;

    /** Up to this many heads fit on a node with {@link #HEAD_SPACING} */
    private static final int WIDE_HEADS = 6;

    private static final int TIGHT_HEAD_SPACING = 2;

    /** The most heads that fit on one side of a node */
    public static final int MAX_HEADS = 9;

    /** Offsets up to this size between two connected heads are straightened out if there is room */
    private static final int SNAP_DISTANCE = 6;

    private static final int ORDERING_SWEEPS = 24;
    private static final int CENTER_ROUNDS = 8;
    private static final int HARD = 1_000_000;

    /**
     * @param nodeWidth    Width of a node
     * @param nodeHeight   Height of a node
     * @param nodeSpacing  Minimum horizontal gap between two nodes of a layer
     * @param lineSpacing  Minimum horizontal gap between a node and a line passing its layer
     * @param trunkSpacing Minimum horizontal distance between two lines passing a layer
     * @param headLength   How far the head of a connection sticks out of its node
     * @param headGap      Vertical distance between a node and the closest horizontal line
     * @param trackPitch   Vertical distance between two horizontal lines
     * @param minLayerGap  Minimum vertical gap between two layers
     */
    public record Config(
            int nodeWidth,
            int nodeHeight,
            int nodeSpacing,
            int lineSpacing,
            int trunkSpacing,
            int headLength,
            int headGap,
            int trackPitch,
            int minLayerGap) {}

    /**
     * A horizontal or vertical line, both ends inclusive.
     *
     * @param source The node whose outgoing connections this line belongs to
     */
    public record Segment(int x1, int y1, int x2, int y2, int source) {}

    /**
     * @param x        Left edge of each node
     * @param y        Top edge of each node
     * @param layer    Layer of each node, 0 is the topmost
     * @param inputs   Number of input heads of each node, ordered left to right
     * @param outputs  Number of output heads of each node, ordered left to right. With shared trunks this is
     *                 0 or 1
     * @param segments The lines connecting the nodes
     */
    public record Result(int[] x, int[] y, int[] layer, int[] inputs, int[] outputs, List<Segment> segments) {}

    /**
     * X offset of a head from the left edge of its node.
     *
     * @param nodeWidth Width of the node
     * @param count     Number of heads on that side of the node
     * @param index     Index of the head, left to right
     */
    public static int headOffset(int nodeWidth, int count, int index) {
        if (count <= 1) return nodeWidth / 2;
        if (count > WIDE_HEADS) {
            // Too many for the regular spacing, these sit closer together
            return nodeWidth / 2 - (count - 1) * TIGHT_HEAD_SPACING / 2 + index * TIGHT_HEAD_SPACING;
        }
        int start = (count % 2 == 0) ? nodeWidth / 2 - 2 : nodeWidth / 2;
        start -= ((count - 1) / 2) * HEAD_SPACING;
        return start + index * HEAD_SPACING;
    }

    /**
     * Number of heads a node has on a side with that many connections. A node only has room for
     * {@link #MAX_HEADS}, beyond that neighbouring connections share a head.
     */
    public static int headCount(int connections) {
        return Math.min(connections, MAX_HEADS);
    }

    // Which of the heads of a side the connection with that index uses
    private static int headIndex(int index, int connections) {
        return connections <= MAX_HEADS ? index : index * MAX_HEADS / connections;
    }

    /**
     * @param sharedTrunks Whether all connections leaving a node share one line and one head. If not, every
     *                     connection runs from an output head of its own to an input head of its own
     * @param edges        Pairs of {parent, child}
     * @param padX         Extra space each node needs to its left and right (for nodes drawn bigger than the others)
     * @param padY         Extra space each node needs above and below
     */
    public static Result compute(
            Config config, boolean sharedTrunks, int nodeCount, int[][] edges, int[] padX, int[] padY) {
        return new LayeredLayout(config, sharedTrunks, nodeCount, padX, padY).run(edges);
    }

    // An item is something that takes up a slot in a layer: a node, or a line passing through
    private static final class Item {
        final int id;
        final int node; // -1 for dummies
        final int owner; // the node whose trunk this is
        final int layer;
        final List<Item> up = new ArrayList<>(2);
        final List<Item> down = new ArrayList<>(2);
        int[] upOffset = new int[0]; // x of the head for up.get(i), relative to x
        int[] downOffset = new int[0]; // x of the head for down.get(i), relative to x
        int pos;
        int x; // x of the center of the node / the line

        Item(int id, int node, int owner, int layer) {
            this.id = id;
            this.node = node;
            this.owner = owner;
            this.layer = layer;
        }

        boolean dummy() {
            return node < 0;
        }

        int offsetOf(Item source) {
            return upOffset[up.indexOf(source)];
        }

        int downOffsetOf(Item target) {
            return downOffset[down.indexOf(target)];
        }
    }

    // All the lines leaving one item towards the next layer
    private static final class Net {
        final Item source;
        final int sourceX;
        final int[] targetX;
        int lo, hi;
        int track;
        boolean jogged;
        int jogX;
        int jogTrack;

        Net(Item source, int sourceX, int[] targetX) {
            this.source = source;
            this.sourceX = sourceX;
            this.targetX = targetX;
            this.lo = sourceX;
            this.hi = sourceX;
            for (int x : targetX) {
                this.lo = Math.min(this.lo, x);
                this.hi = Math.max(this.hi, x);
            }
        }
    }

    private final Config cfg;
    private final boolean sharedTrunks;
    private final int n;
    private final int[] padX;
    private final int[] padY;
    private final List<TreeSet<Integer>> children = new ArrayList<>();
    private final List<TreeSet<Integer>> parents = new ArrayList<>();
    private final int[] layer;
    private final List<Item> items = new ArrayList<>();
    private final List<List<Item>> layers = new ArrayList<>();
    private Item[] nodeItem;

    private LayeredLayout(Config cfg, boolean sharedTrunks, int n, int[] padX, int[] padY) {
        this.cfg = cfg;
        this.sharedTrunks = sharedTrunks;
        this.n = n;
        this.padX = padX;
        this.padY = padY;
        this.layer = new int[n];
    }

    private Result run(int[][] edges) {
        if (n == 0) return new Result(new int[0], new int[0], new int[0], new int[0], new int[0], List.of());

        for (int i = 0; i < n; i++) {
            children.add(new TreeSet<>());
            parents.add(new TreeSet<>());
        }
        for (int[] edge : edges) {
            int from = edge[0], to = edge[1];
            if (from == to || from < 0 || to < 0 || from >= n || to >= n) continue;
            children.get(from).add(to);
            parents.get(to).add(from);
        }

        int[] order = topologicalOrder();
        removeRedundantEdges(order);
        assignLayers(order);
        buildItems();
        orderLayers();
        assignHeads();
        assignX();
        return route();
    }

    // ========================
    // Cleanup
    // ========================

    /**
     * Kahn's algorithm, always continuing with the lowest ready node. Should the graph contain a cycle, the
     * incoming edges of the lowest node that is stuck are dropped, which leaves a DAG behind.
     */
    private int[] topologicalOrder() {
        int[] order = new int[n];
        int[] pending = new int[n];
        boolean[] done = new boolean[n];
        PriorityQueue<Integer> ready = new PriorityQueue<>();
        for (int v = 0; v < n; v++) {
            pending[v] = parents.get(v).size();
            if (pending[v] == 0) ready.add(v);
        }

        int count = 0;
        while (count < n) {
            if (ready.isEmpty()) {
                int stuck = 0;
                while (done[stuck]) stuck++;
                for (int parent : new ArrayList<>(parents.get(stuck))) {
                    if (!done[parent]) {
                        parents.get(stuck).remove(parent);
                        children.get(parent).remove(stuck);
                    }
                }
                pending[stuck] = 0;
                ready.add(stuck);
                continue;
            }

            int v = ready.poll();
            done[v] = true;
            order[count++] = v;
            for (int child : children.get(v)) {
                if (--pending[child] == 0) ready.add(child);
            }
        }
        return order;
    }

    /**
     * Transitive reduction: drops every edge whose child can also be reached through another child.
     */
    private void removeRedundantEdges(int[] order) {
        BitSet[] reach = new BitSet[n];
        for (int i = n - 1; i >= 0; i--) {
            int u = order[i];
            List<Integer> direct = new ArrayList<>(children.get(u));
            BitSet reachable = new BitSet(n);
            for (int child : direct) {
                reachable.set(child);
                reachable.or(reach[child]);
            }
            reach[u] = reachable;

            for (int child : direct) {
                for (int other : direct) {
                    if (other != child && reach[other].get(child)) {
                        children.get(u).remove(child);
                        parents.get(child).remove(u);
                        break;
                    }
                }
            }
        }
    }

    // ========================
    // Layers
    // ========================

    private void assignLayers(int[] order) {
        for (int v : order) {
            int l = 0;
            for (int parent : parents.get(v)) l = Math.max(l, layer[parent] + 1);
            layer[v] = l;
        }

        // Children are final before their parents are looked at, so one pass is enough
        for (int i = n - 1; i >= 0; i--) {
            int v = order[i];
            if (children.get(v).size() <= parents.get(v).size()) continue;

            int lowest = Integer.MAX_VALUE;
            for (int child : children.get(v)) lowest = Math.min(lowest, layer[child]);
            layer[v] = Math.max(layer[v], lowest - 1);
        }
    }

    // ========================
    // Trunks
    // ========================

    private void buildItems() {
        int layerCount = 0;
        for (int l : layer) layerCount = Math.max(layerCount, l + 1);
        for (int i = 0; i < layerCount; i++) layers.add(new ArrayList<>());

        nodeItem = new Item[n];
        for (int v = 0; v < n; v++) {
            nodeItem[v] = new Item(items.size(), v, v, layer[v]);
            items.add(nodeItem[v]);
        }

        if (!sharedTrunks) {
            // Every connection gets a chain of its own
            for (int u = 0; u < n; u++) {
                for (int child : children.get(u)) {
                    Item line = nodeItem[u];
                    for (int l = layer[u] + 1; l < layer[child]; l++) {
                        Item dummy = new Item(items.size(), -1, u, l);
                        items.add(dummy);
                        link(line, dummy);
                        line = dummy;
                    }
                    link(line, nodeItem[child]);
                }
            }
            return;
        }

        for (int u = 0; u < n; u++) {
            int deepest = -1;
            for (int child : children.get(u)) deepest = Math.max(deepest, layer[child]);

            Item trunk = nodeItem[u];
            for (int l = layer[u] + 1; l <= deepest; l++) {
                for (int child : children.get(u)) {
                    if (layer[child] == l) link(trunk, nodeItem[child]);
                }
                if (l < deepest) {
                    Item dummy = new Item(items.size(), -1, u, l);
                    items.add(dummy);
                    link(trunk, dummy);
                    trunk = dummy;
                }
            }
        }
    }

    private static void link(Item upper, Item lower) {
        upper.down.add(lower);
        lower.up.add(upper);
    }

    // ========================
    // Ordering
    // ========================

    private void orderLayers() {
        // Depth first from the sources, this keeps everything hanging off a node next to each other
        List<Item> sources = new ArrayList<>();
        for (Item item : items) {
            if (item.up.isEmpty()) sources.add(item);
        }
        sources.sort(Comparator.<Item>comparingInt(item -> item.layer).thenComparingInt(item -> item.node));

        boolean[] seen = new boolean[items.size()];
        Deque<Item> stack = new ArrayDeque<>();
        for (int i = sources.size() - 1; i >= 0; i--) stack.push(sources.get(i));
        while (!stack.isEmpty()) {
            Item item = stack.pop();
            if (seen[item.id]) continue;
            seen[item.id] = true;
            layers.get(item.layer).add(item);
            for (int i = item.down.size() - 1; i >= 0; i--) stack.push(item.down.get(i));
        }
        updatePositions();

        int best = countCrossings();
        int[] bestPos = savePositions();
        for (int sweep = 0; sweep < ORDERING_SWEEPS && best > 0; sweep++) {
            if (sweep % 2 == 0) {
                for (int l = 1; l < layers.size(); l++) reorder(layers.get(l), true);
            } else {
                for (int l = layers.size() - 2; l >= 0; l--) reorder(layers.get(l), false);
            }
            transpose();

            int crossings = countCrossings();
            if (crossings < best) {
                best = crossings;
                bestPos = savePositions();
            }
        }
        restorePositions(bestPos);

        Comparator<Item> byPos = Comparator.comparingInt(item -> item.pos);
        for (Item item : items) {
            item.up.sort(byPos);
            item.down.sort(byPos);
        }
    }

    /**
     * Sorts the items of a layer by the average position of their neighbours in the layer above/below.
     * Items without such neighbours keep their slot, equal items keep their order.
     */
    private void reorder(List<Item> layerItems, boolean useUp) {
        int size = layerItems.size();
        double[] key = new double[items.size()];
        List<Item> movable = new ArrayList<>(size);
        for (Item item : layerItems) {
            List<Item> neighbours = useUp ? item.up : item.down;
            if (neighbours.isEmpty()) continue;

            double sum = 0;
            for (Item neighbour : neighbours) sum += neighbour.pos;
            key[item.id] = sum / neighbours.size();
            movable.add(item);
        }
        movable.sort(Comparator.comparingDouble(item -> key[item.id]));

        int next = 0;
        for (int i = 0; i < size; i++) {
            Item current = layerItems.get(i);
            if ((useUp ? current.up : current.down).isEmpty()) continue;
            layerItems.set(i, movable.get(next++));
        }
        for (int i = 0; i < size; i++) layerItems.get(i).pos = i;
    }

    /**
     * Swaps neighbouring items for as long as that removes crossings.
     */
    private void transpose() {
        boolean improved = true;
        for (int round = 0; improved && round < 32; round++) {
            improved = false;
            for (List<Item> layerItems : layers) {
                for (int i = 0; i + 1 < layerItems.size(); i++) {
                    Item left = layerItems.get(i), right = layerItems.get(i + 1);
                    if (crossingsBetween(right, left) < crossingsBetween(left, right)) {
                        layerItems.set(i, right);
                        layerItems.set(i + 1, left);
                        right.pos = i;
                        left.pos = i + 1;
                        improved = true;
                    }
                }
            }
        }
    }

    // Crossings between the connections of two items of the same layer, if left is placed left of right
    private static int crossingsBetween(Item left, Item right) {
        int count = 0;
        for (Item a : left.up) {
            for (Item b : right.up) if (a.pos > b.pos) count++;
        }
        for (Item a : left.down) {
            for (Item b : right.down) if (a.pos > b.pos) count++;
        }
        return count;
    }

    private int countCrossings() {
        int total = 0;
        for (int l = 0; l + 1 < layers.size(); l++) {
            int[] tree = new int[layers.get(l + 1).size() + 1];
            int added = 0;
            for (Item upper : layers.get(l)) {
                for (Item lower : upper.down) {
                    int notRight = 0;
                    for (int i = lower.pos + 1; i > 0; i -= i & -i) notRight += tree[i];
                    total += added - notRight;
                }
                for (Item lower : upper.down) {
                    for (int i = lower.pos + 1; i < tree.length; i += i & -i) tree[i]++;
                    added++;
                }
            }
        }
        return total;
    }

    private void updatePositions() {
        for (List<Item> layerItems : layers) {
            for (int i = 0; i < layerItems.size(); i++) layerItems.get(i).pos = i;
        }
    }

    private int[] savePositions() {
        int[] positions = new int[items.size()];
        for (Item item : items) positions[item.id] = item.pos;
        return positions;
    }

    private void restorePositions(int[] positions) {
        for (Item item : items) item.pos = positions[item.id];
        for (List<Item> layerItems : layers) layerItems.sort(Comparator.comparingInt(item -> item.pos));
    }

    // ========================
    // X coordinates
    // ========================

    /**
     * Decides which input head of a node belongs to which parent: heads are handed out left to right in the
     * order of the parents, so the lines into a node never cross each other. Without shared trunks the same
     * is done for the output heads and the children.
     */
    private void assignHeads() {
        for (Item item : items) {
            int count = item.up.size();
            item.upOffset = new int[count];
            item.downOffset = new int[item.down.size()];
            if (item.dummy()) continue;
            for (int i = 0; i < count; i++) {
                item.upOffset[i] =
                        headOffset(cfg.nodeWidth(), headCount(count), headIndex(i, count)) - cfg.nodeWidth() / 2;
            }
            if (sharedTrunks) continue;
            int downCount = item.down.size();
            for (int i = 0; i < downCount; i++) {
                item.downOffset[i] = headOffset(cfg.nodeWidth(), headCount(downCount), headIndex(i, downCount))
                        - cfg.nodeWidth() / 2;
            }
        }
    }

    // Minimum distance between the x of two neighbouring items
    private int separation(Item a, Item b) {
        if (a.dummy() && b.dummy()) return cfg.trunkSpacing();
        if (a.dummy()) return cfg.nodeWidth() / 2 + cfg.lineSpacing() + padX[b.node];
        if (b.dummy()) return cfg.nodeWidth() / 2 + cfg.lineSpacing() + padX[a.node];
        return cfg.nodeWidth() + cfg.nodeSpacing() + padX[a.node] + padX[b.node];
    }

    private void assignX() {
        Set<Long> conflicts = findConflicts();

        // The four layouts: (top-down | bottom-up) x (left to right | right to left)
        int[][] layouts = new int[4][];
        int[] min = new int[4], max = new int[4];
        int narrowest = 0;
        for (int i = 0; i < 4; i++) {
            layouts[i] = alignAndCompact(i < 2, i % 2 == 0, conflicts);
            min[i] = Integer.MAX_VALUE;
            max[i] = Integer.MIN_VALUE;
            for (int x : layouts[i]) {
                min[i] = Math.min(min[i], x);
                max[i] = Math.max(max[i], x);
            }
            if (max[i] - min[i] < max[narrowest] - min[narrowest]) narrowest = i;
        }

        // Line them up on the narrowest one and take the middle of the four candidates
        for (int i = 0; i < 4; i++) {
            int delta = i % 2 == 0 ? min[narrowest] - min[i] : max[narrowest] - max[i];
            for (int j = 0; j < layouts[i].length; j++) layouts[i][j] += delta;
        }
        int[] candidates = new int[4];
        for (Item item : items) {
            for (int i = 0; i < 4; i++) candidates[i] = layouts[i][item.id];
            Arrays.sort(candidates);
            item.x = Math.floorDiv(candidates[1] + candidates[2], 2);
        }

        // Centering can leave an item a pixel or two next to a line it could be straight under, because the
        // other end is blocked. Straightening afterwards lets the item itself make that last step
        if (!sharedTrunks) center();
        straighten();
    }

    /**
     * Used without shared trunks, where every child has a line of its own and a parent that is not centered
     * over its children stands out. Sweeps over the layers, alternately moving the children of an item as a
     * group under it and moving the item over its children. Nothing is pushed aside for this, items only move
     * into room that is free, so the order and the spacing of a layer stay intact.
     */
    private void center() {
        List<List<Item>> byPriority = new ArrayList<>();
        for (List<Item> layerItems : layers) {
            List<Item> sorted = new ArrayList<>(layerItems);
            sorted.sort(Comparator.<Item>comparingInt(item -> -item.down.size()).thenComparingInt(item -> item.pos));
            byPriority.add(sorted);
        }

        for (int round = 0; round < CENTER_ROUNDS; round++) {
            for (int l = 0; l + 1 < layers.size(); l++) {
                for (Item item : byPriority.get(l)) centerChildren(item);
                for (Item item : byPriority.get(l + 1)) centerBetweenParents(item);
            }
            for (int l = layers.size() - 2; l >= 0; l--) {
                for (Item item : byPriority.get(l)) centerOverChildren(item);
            }
        }
    }

    // How far the heads of an item are from being centered over the heads they connect to below
    private static int childrenOffset(Item item) {
        int count = item.down.size();
        Item first = item.down.get(0), last = item.down.get(count - 1);
        int targets = first.x + first.offsetOf(item) + last.x + last.offsetOf(item);
        int heads = 2 * item.x + item.downOffset[0] + item.downOffset[count - 1];
        return Math.floorDiv(targets - heads, 2);
    }

    // The furthest an item can move in that direction (-1 or 1) without getting too close to its neighbour
    private int room(Item item, int direction) {
        List<Item> layerItems = layers.get(item.layer);
        int index = item.pos + direction;
        if (index < 0 || index >= layerItems.size()) return Integer.MAX_VALUE / 2;
        Item neighbour = layerItems.get(index);
        return Math.max(0, Math.abs(neighbour.x - item.x) - separation(item, neighbour));
    }

    private void centerOverChildren(Item item) {
        if (item.down.isEmpty()) return;
        int move = childrenOffset(item);
        item.x += move > 0 ? Math.min(move, room(item, 1)) : -Math.min(-move, room(item, -1));
    }

    /**
     * Moves the children that belong to this item alone, all by the same distance. They are next to each
     * other, apart from children with further parents, so only those and the two ends can be in the way.
     */
    private void centerChildren(Item item) {
        if (item.down.isEmpty()) return;
        int move = -childrenOffset(item);
        if (move == 0) return;

        int direction = move > 0 ? 1 : -1;
        int distance = Math.abs(move);
        List<Item> layerItems = layers.get(item.layer + 1);
        for (Item child : item.down) {
            if (child.up.size() != 1) continue;
            int index = child.pos + direction;
            boolean sibling = index >= 0
                    && index < layerItems.size()
                    && layerItems.get(index).up.size() == 1
                    && layerItems.get(index).up.get(0) == item;
            if (!sibling) distance = Math.min(distance, room(child, direction));
        }
        if (distance == 0) return;
        for (Item child : item.down) {
            if (child.up.size() == 1) child.x += direction * distance;
        }
    }

    // An item with several parents goes in the middle between them
    private void centerBetweenParents(Item item) {
        int count = item.up.size();
        if (count < 2) return;
        Item first = item.up.get(0), last = item.up.get(count - 1);
        int sources = first.x + first.downOffsetOf(item) + last.x + last.downOffsetOf(item);
        int heads = 2 * item.x + item.upOffset[0] + item.upOffset[count - 1];
        int move = Math.floorDiv(sources - heads, 2);
        item.x += move > 0 ? Math.min(move, room(item, 1)) : -Math.min(-move, room(item, -1));
    }

    /**
     * Finds connections that cross a long line. Long lines win, so those connections must not be made
     * vertical (Brandes &amp; Köpf, type 1 conflicts).
     */
    private Set<Long> findConflicts() {
        Set<Long> conflicts = new HashSet<>();
        for (int l = 1; l < layers.size(); l++) {
            List<Item> upper = layers.get(l - 1), lower = layers.get(l);
            int leftBound = 0, scanned = 0;
            for (int i = 0; i < lower.size(); i++) {
                Item item = lower.get(i);
                Item inner = item.dummy() && item.up.getFirst().dummy() ? item.up.getFirst() : null;
                if (inner == null && i < lower.size() - 1) continue;

                int rightBound = inner != null ? inner.pos : upper.size();
                for (; scanned <= i; scanned++) {
                    Item scan = lower.get(scanned);
                    for (Item above : scan.up) {
                        if ((above.pos < leftBound || above.pos > rightBound) && !(above.dummy() && scan.dummy())) {
                            conflicts.add(pairKey(above, scan));
                        }
                    }
                }
                leftBound = rightBound;
            }
        }
        return conflicts;
    }

    private long pairKey(Item a, Item b) {
        return (long) Math.min(a.id, b.id) * items.size() + Math.max(a.id, b.id);
    }

    /**
     * One of the four Brandes &amp; Köpf layouts. Every item tries to line up with its median neighbour in
     * the layer handled before it, which forms vertical blocks. The blocks are then pushed together.
     *
     * <p>Blocks line up heads, not node centers, so a line stays straight even when it enters a node
     * through one of several heads.</p>
     */
    private int[] alignAndCompact(boolean topDown, boolean leftToRight, Set<Long> conflicts) {
        int count = items.size();
        int layerCount = layers.size();
        int[] root = new int[count];
        int[] shift = new int[count]; // x of an item relative to its block
        for (int i = 0; i < count; i++) root[i] = i;

        for (int l = 0; l < layerCount; l++) {
            List<Item> layerItems = layers.get(topDown ? l : layerCount - 1 - l);
            int bound = leftToRight ? -1 : Integer.MAX_VALUE;
            for (int i = 0; i < layerItems.size(); i++) {
                Item item = layerItems.get(leftToRight ? i : layerItems.size() - 1 - i);
                List<Item> neighbours = topDown ? item.up : item.down;
                if (neighbours.isEmpty()) continue;

                int lowMedian = (neighbours.size() - 1) / 2, highMedian = neighbours.size() / 2;
                int first = leftToRight ? lowMedian : highMedian;
                int second = leftToRight ? highMedian : lowMedian;
                for (int m = first; ; m = second) {
                    Item neighbour = neighbours.get(m);
                    boolean free = leftToRight ? bound < neighbour.pos : bound > neighbour.pos;
                    if (free && !conflicts.contains(pairKey(item, neighbour))) {
                        root[item.id] = root[neighbour.id];
                        shift[item.id] = shift[neighbour.id]
                                + (topDown
                                        ? neighbour.downOffsetOf(item) - item.offsetOf(neighbour)
                                        : neighbour.offsetOf(item) - item.downOffsetOf(neighbour));
                        bound = neighbour.pos;
                        break;
                    }
                    if (m == second) break;
                }
            }
        }

        // Blocks next to each other have to keep their distance
        int dir = leftToRight ? 1 : -1;
        Map<Long, Integer> distance = new LinkedHashMap<>();
        for (List<Item> layerItems : layers) {
            Item previous = null;
            for (int i = 0; i < layerItems.size(); i++) {
                Item item = layerItems.get(leftToRight ? i : layerItems.size() - 1 - i);
                if (previous != null) {
                    int required = separation(previous, item) + dir * (shift[previous.id] - shift[item.id]);
                    distance.merge((long) root[previous.id] * count + root[item.id], required, Math::max);
                }
                previous = item;
            }
        }

        List<List<int[]>> incoming = new ArrayList<>(count), outgoing = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            incoming.add(new ArrayList<>(2));
            outgoing.add(new ArrayList<>(2));
        }
        int[] pending = new int[count];
        for (Map.Entry<Long, Integer> entry : distance.entrySet()) {
            int from = (int) (entry.getKey() / count), to = (int) (entry.getKey() % count);
            outgoing.get(from).add(new int[] {to, entry.getValue()});
            incoming.get(to).add(new int[] {from, entry.getValue()});
            pending[to]++;
        }

        int[] sorted = new int[count];
        int sortedCount = 0;
        for (int i = 0; i < count; i++) {
            if (pending[i] == 0) sorted[sortedCount++] = i;
        }
        for (int i = 0; i < sortedCount; i++) {
            for (int[] edge : outgoing.get(sorted[i])) {
                if (--pending[edge[0]] == 0) sorted[sortedCount++] = edge[0];
            }
        }

        // As far towards the start as possible, then close the gaps this leaves behind
        int[] blockX = new int[count];
        for (int i = 0; i < sortedCount; i++) {
            int block = sorted[i];
            for (int[] edge : incoming.get(block)) blockX[block] = Math.max(blockX[block], blockX[edge[0]] + edge[1]);
        }
        for (int i = sortedCount - 1; i >= 0; i--) {
            int block = sorted[i];
            int limit = Integer.MAX_VALUE;
            for (int[] edge : outgoing.get(block)) limit = Math.min(limit, blockX[edge[0]] - edge[1]);
            if (limit != Integer.MAX_VALUE) blockX[block] = Math.max(blockX[block], limit);
        }

        int[] xs = new int[count];
        for (int i = 0; i < count; i++) xs[i] = dir * blockX[root[i]] + shift[i];
        return xs;
    }

    /**
     * Averaging the four layouts can leave connected heads a few pixels apart. Where an item has no straight
     * line yet and there is room, it is moved over to get one.
     */
    private void straighten() {
        for (int pass = 0; pass < 2; pass++) {
            for (List<Item> layerItems : layers) {
                for (int i = 0; i < layerItems.size(); i++) {
                    Item item = layerItems.get(i);
                    int move = 0;
                    boolean straight = false;
                    for (int j = 0; j < item.up.size() + item.down.size(); j++) {
                        int delta;
                        if (j < item.up.size()) {
                            Item above = item.up.get(j);
                            delta = above.x + above.downOffsetOf(item) - (item.x + item.upOffset[j]);
                        } else {
                            int k = j - item.up.size();
                            Item below = item.down.get(k);
                            delta = below.x + below.offsetOf(item) - (item.x + item.downOffset[k]);
                        }
                        if (delta == 0) straight = true;
                        else if (Math.abs(delta) <= SNAP_DISTANCE && (move == 0 || Math.abs(delta) < Math.abs(move)))
                            move = delta;
                    }
                    if (straight || move == 0) continue;

                    int x = item.x + move;
                    if (i > 0 && x - layerItems.get(i - 1).x < separation(layerItems.get(i - 1), item)) continue;
                    if (i + 1 < layerItems.size()
                            && layerItems.get(i + 1).x - x < separation(item, layerItems.get(i + 1))) continue;
                    item.x = x;
                }
            }
        }
    }

    // ========================
    // Routing
    // ========================

    private Result route() {
        int layerCount = layers.size();
        int[] layerY = new int[layerCount];
        int[] layerPad = new int[layerCount];
        for (int v = 0; v < n; v++) layerPad[layer[v]] = Math.max(layerPad[layer[v]], padY[v]);

        List<Segment> segments = new ArrayList<>();
        for (int zone = 0; zone + 1 < layerCount; zone++) {
            List<int[]> straight = new ArrayList<>(); // {x, owner}
            List<Net> nets = new ArrayList<>();
            TreeSet<Integer> columns = new TreeSet<>();
            for (Item source : layers.get(zone)) {
                if (source.down.isEmpty()) continue;

                int[] targetX = new int[source.down.size()];
                for (int i = 0; i < targetX.length; i++) {
                    Item target = source.down.get(i);
                    targetX[i] = target.x + target.offsetOf(source);
                    columns.add(targetX[i]);
                }

                if (sharedTrunks) {
                    columns.add(source.x);
                    if (targetX.length == 1 && targetX[0] == source.x) straight.add(new int[] {source.x, source.owner});
                    else nets.add(new Net(source, source.x, targetX));
                    continue;
                }
                // One net per output head. A head has more than one connection only if the node ran out of heads
                for (int i = 0, end; i < targetX.length; i = end) {
                    end = i + 1;
                    while (end < targetX.length && source.downOffset[end] == source.downOffset[i]) end++;

                    int sourceX = source.x + source.downOffset[i];
                    columns.add(sourceX);
                    if (end == i + 1 && targetX[i] == sourceX) straight.add(new int[] {sourceX, source.owner});
                    else nets.add(new Net(source, sourceX, Arrays.copyOfRange(targetX, i, end)));
                }
            }

            int jogs = assignTracks(nets, columns);
            int tracks = 0;
            for (Net net : nets) tracks = Math.max(tracks, net.track + 1);

            // The tracks sit in the middle of the gap between the two layers
            int rows = jogs + tracks;
            int needed = cfg.headGap() * 2 + (rows == 0 ? 0 : (rows - 1) * cfg.trackPitch() + 1);
            int gap = Math.max(cfg.minLayerGap(), needed);
            int zoneTop = layerY[zone] + cfg.nodeHeight() + layerPad[zone];
            int firstRow = zoneTop + cfg.headGap() + (gap - needed) / 2;
            layerY[zone + 1] = zoneTop + gap + layerPad[zone + 1];

            int top = layerY[zone] + cfg.nodeHeight() - 1 + cfg.headLength();
            int bottom = layerY[zone + 1] - cfg.headLength();
            for (int[] line : straight) {
                segments.add(new Segment(line[0], top, line[0], bottom, line[1]));
            }
            for (Net net : nets) {
                int owner = net.source.owner;
                int y = firstRow + (jogs + net.track) * cfg.trackPitch();
                if (net.jogged) {
                    int jogY = firstRow + net.jogTrack * cfg.trackPitch();
                    segments.add(new Segment(net.sourceX, top, net.sourceX, jogY, owner));
                    segments.add(new Segment(
                            Math.min(net.sourceX, net.jogX), jogY, Math.max(net.sourceX, net.jogX), jogY, owner));
                    segments.add(new Segment(net.jogX, jogY, net.jogX, y, owner));
                } else {
                    segments.add(new Segment(net.sourceX, top, net.sourceX, y, owner));
                }
                segments.add(new Segment(net.lo, y, net.hi, y, owner));
                for (int x : net.targetX) segments.add(new Segment(x, y, x, bottom, owner));
            }
        }

        // The part of a long line that passes a layer
        for (Item item : items) {
            if (!item.dummy()) continue;
            int y = layerY[item.layer];
            segments.add(new Segment(
                    item.x, y - cfg.headLength(), item.x, y + cfg.nodeHeight() - 1 + cfg.headLength(), item.owner));
        }

        int[] x = new int[n], y = new int[n], inputs = new int[n], outputs = new int[n];
        for (int v = 0; v < n; v++) {
            x[v] = nodeItem[v].x - cfg.nodeWidth() / 2;
            y[v] = layerY[layer[v]];
            inputs[v] = headCount(nodeItem[v].up.size());
            outputs[v] = sharedTrunks ? Math.min(1, nodeItem[v].down.size()) : headCount(nodeItem[v].down.size());
        }
        return new Result(x, y, layer.clone(), inputs, outputs, segments);
    }

    // Whether two nets are close enough that they cannot use the same track
    private static boolean interact(Net a, Net b) {
        return a.lo <= b.hi + 2 && b.lo <= a.hi + 2;
    }

    /**
     * What it costs to put a above b: one for every crossing. Running a line of a down the same column the
     * line of b comes down through from its node would merge the two, which must not happen.
     */
    private static int cost(Net a, Net b) {
        int cost = 0;
        if (b.sourceX > a.lo && b.sourceX < a.hi) cost++;
        for (int x : a.targetX) {
            if (x > b.lo && x < b.hi) cost++;
            if (Math.abs(x - b.sourceX) <= 1) cost += HARD;
        }
        return cost;
    }

    /**
     * Stacks the nets of a zone. Each pair of nets that cannot share a track is put in the order with the
     * fewest crossings, most important pairs first, as long as that does not contradict earlier decisions.
     *
     * <p>If two nets each need to be above the other, one of them leaves its node with a small jog to the
     * side on a track of its own.</p>
     *
     * @return the number of extra tracks used for jogs, these come before the regular tracks
     */
    private int assignTracks(List<Net> nets, TreeSet<Integer> columns) {
        int count = nets.size();
        if (count == 0) return 0;

        List<int[]> preferences = new ArrayList<>(); // {above, below, gain}
        for (int a = 0; a < count; a++) {
            for (int b = a + 1; b < count; b++) {
                if (!interact(nets.get(a), nets.get(b))) continue;
                int costAB = cost(nets.get(a), nets.get(b)), costBA = cost(nets.get(b), nets.get(a));
                if (costAB >= HARD && costBA >= HARD) {
                    // Neither order works. Take the cheaper one, the second entry then forces a jog
                    int upper = costAB <= costBA ? a : b, lower = upper == a ? b : a;
                    preferences.add(new int[] {upper, lower, HARD + Math.abs(costAB - costBA)});
                    preferences.add(new int[] {lower, upper, HARD});
                } else if (costBA > costAB) {
                    preferences.add(new int[] {a, b, costBA - costAB});
                } else if (costAB > costBA) {
                    preferences.add(new int[] {b, a, costAB - costBA});
                }
            }
        }
        preferences.sort(Comparator.comparingInt(p -> -p[2])); // stable, ties stay in index order

        BitSet[] below = new BitSet[count]; // everything a net is above of, directly or not
        List<List<Integer>> above = new ArrayList<>(count); // the nets directly above a net
        for (int i = 0; i < count; i++) {
            below[i] = new BitSet(count);
            above.add(new ArrayList<>());
        }

        int jogs = 0;
        for (int[] preference : preferences) {
            int upper = preference[0], lower = preference[1];
            if (!below[lower].get(upper)) {
                stack(upper, lower, below, above);
            } else if (preference[2] >= HARD / 2 && !nets.get(upper).jogged) {
                // upper ends up below lower, so it has to get out of the column lower is using
                Net net = nets.get(upper);
                int towards = net.lo + net.hi >= 2 * net.sourceX ? 1 : -1;
                for (int distance = HEAD_SPACING; distance < 64 && !net.jogged; distance++) {
                    for (int side = 0; side < 2 && !net.jogged; side++) {
                        int x = net.sourceX + (side == 0 ? towards : -towards) * distance;
                        Integer left = columns.floor(x), right = columns.ceiling(x);
                        if ((left != null && x - left < HEAD_SPACING) || (right != null && right - x < HEAD_SPACING))
                            continue;
                        net.jogged = true;
                        net.jogX = x;
                        net.jogTrack = jogs++;
                        net.lo = x;
                        net.hi = x;
                        for (int target : net.targetX) {
                            net.lo = Math.min(net.lo, target);
                            net.hi = Math.max(net.hi, target);
                        }
                        columns.add(x);
                    }
                }
            }
        }

        // Whatever has no order yet but still cannot share a track
        for (int a = 0; a < count; a++) {
            for (int b = a + 1; b < count; b++) {
                if (interact(nets.get(a), nets.get(b)) && !below[a].get(b) && !below[b].get(a)) {
                    stack(a, b, below, above);
                }
            }
        }

        int[] track = new int[count];
        Arrays.fill(track, -1);
        for (int i = 0; i < count; i++) nets.get(i).track = trackOf(i, above, track);
        return jogs;
    }

    private static void stack(int upper, int lower, BitSet[] below, List<List<Integer>> above) {
        above.get(lower).add(upper);
        for (int i = 0; i < below.length; i++) {
            if (i == upper || below[i].get(upper)) {
                below[i].set(lower);
                below[i].or(below[lower]);
            }
        }
    }

    private static int trackOf(int net, List<List<Integer>> above, int[] track) {
        if (track[net] >= 0) return track[net];
        int result = 0;
        for (int upper : above.get(net)) result = Math.max(result, trackOf(upper, above, track) + 1);
        return track[net] = result;
    }
}

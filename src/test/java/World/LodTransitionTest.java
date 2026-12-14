package World;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class LodTransitionTest {

    private static final LodNode PARENT = new LodNode(1, 0, 0);
    private static final List<LodNode> CHILDREN = children(PARENT);
    private static final Predicate<LodNode> ALL_READY = node -> true;
    private static final Predicate<LodNode> NONE_READY = node -> false;

    private static List<LodNode> children(LodNode node) {
        List<LodNode> children = new ArrayList<>();
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                children.add(new LodNode(node.level() - 1, node.x() * 2 + dx, node.z() * 2 + dz));
            }
        }
        return children;
    }

    private static Set<LodNode> draw(List<LodNode> target, List<LodNode> drawn, Predicate<LodNode> isReady) {
        return new HashSet<>(LodTransition.nodesToDraw(target, drawn, isReady));
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    // Every chunk the nodes cover, failing if any chunk is covered twice
    private static Set<Long> coverage(List<LodNode> nodes) {
        Set<Long> covered = new HashSet<>();
        for (LodNode node : nodes) {
            for (int x = node.minChunkX(); x <= node.maxChunkX(); x++) {
                for (int z = node.minChunkZ(); z <= node.maxChunkZ(); z++) {
                    assertTrue(covered.add(key(x, z)), "chunk " + x + "," + z + " drawn twice");
                }
            }
        }
        return covered;
    }

    @Test
    void nothingToDrawWhenTargetIsEmpty() {
        assertTrue(LodTransition.nodesToDraw(List.of(), List.of(PARENT), ALL_READY).isEmpty());
    }

    @Test
    void newAreaShowsOnlyItsReadyNodes() {
        LodNode ready = CHILDREN.get(0);

        Set<LodNode> drawn = draw(CHILDREN, List.of(), node -> node.equals(ready));

        assertEquals(Set.of(ready), drawn);
    }

    @Test
    void unchangedNodesStayDrawn() {
        Set<LodNode> drawn = draw(List.of(PARENT), List.of(PARENT), ALL_READY);

        assertEquals(Set.of(PARENT), drawn);
    }

    @Test
    void splitKeepsParentUntilEveryChildIsReady() {
        LodNode missing = CHILDREN.get(3);

        Set<LodNode> drawn = draw(CHILDREN, List.of(PARENT), node -> !node.equals(missing));

        assertEquals(Set.of(PARENT), drawn);
    }

    @Test
    void splitSwapsToChildrenOnceAllAreReady() {
        Set<LodNode> drawn = draw(CHILDREN, List.of(PARENT), ALL_READY);

        assertEquals(new HashSet<>(CHILDREN), drawn);
    }

    @Test
    void mergeKeepsChildrenUntilParentIsReady() {
        Set<LodNode> drawn = draw(List.of(PARENT), CHILDREN, NONE_READY);

        assertEquals(new HashSet<>(CHILDREN), drawn);
    }

    @Test
    void mergeSwapsToParentOnceItIsReady() {
        Set<LodNode> drawn = draw(List.of(PARENT), CHILDREN, ALL_READY);

        assertEquals(Set.of(PARENT), drawn);
    }

    @Test
    void nestedSplitWaitsForTheWholeArea() {
        // A level 2 node splits into three level 1 nodes, and the fourth splits further into chunks
        LodNode grandparent = new LodNode(2, 0, 0);
        List<LodNode> level1 = children(grandparent);
        List<LodNode> target = new ArrayList<>(level1.subList(0, 3));
        List<LodNode> chunks = children(level1.get(3));
        target.addAll(chunks);
        LodNode missing = chunks.get(2);

        Set<LodNode> waiting = draw(target, List.of(grandparent), node -> !node.equals(missing));
        Set<LodNode> swapped = draw(target, List.of(grandparent), ALL_READY);

        assertEquals(Set.of(grandparent), waiting);
        assertEquals(new HashSet<>(target), swapped);
    }

    @Test
    void separateAreasSwapIndependently() {
        LodNode otherParent = new LodNode(1, 5, 5);
        List<LodNode> otherChildren = children(otherParent);
        List<LodNode> target = new ArrayList<>(CHILDREN);
        target.addAll(otherChildren);
        Set<LodNode> readyNodes = new HashSet<>(CHILDREN);

        Set<LodNode> drawn = draw(target, List.of(PARENT, otherParent), readyNodes::contains);

        Set<LodNode> expected = new HashSet<>(CHILDREN);
        expected.add(otherParent);
        assertEquals(expected, drawn);
    }

    @Test
    void nodesOutsideTheTargetAreDropped() {
        LodNode leftBehind = new LodNode(1, 7, 7);

        Set<LodNode> drawn = draw(List.of(PARENT), List.of(PARENT, leftBehind), ALL_READY);

        assertEquals(Set.of(PARENT), drawn);
    }

    @Test
    void movingNeverDrawsAChunkTwiceOrUncoversOneThatStaysInRange() {
        // Only old or target nodes are drawn, no chunk twice, and a drawn chunk still in range stays drawn
        int detail = 8, render = 32;
        Random random = new Random(42);
        int px = 0, pz = 0;
        List<LodNode> drawn = LodSelection.select(px, pz, detail, render);

        for (int step = 0; step < 200; step++) {
            px += random.nextInt(5) - 2;
            pz += random.nextInt(5) - 2;
            List<LodNode> target = LodSelection.select(px, pz, detail, render);
            // Readiness is fixed per node within a frame, like a mesh that is either built or not
            Map<LodNode, Boolean> ready = new HashMap<>();
            Predicate<LodNode> isReady = node -> ready.computeIfAbsent(node, n -> random.nextInt(3) > 0);

            Set<Long> before = coverage(drawn);
            Set<Long> inRange = coverage(target);
            List<LodNode> next = LodTransition.nodesToDraw(target, drawn, isReady);
            Set<Long> after = coverage(next);

            for (long chunk : before) {
                if (inRange.contains(chunk)) {
                    assertTrue(after.contains(chunk), "step " + step + " left a hole at a chunk that was drawn");
                }
            }
            for (LodNode node : next) {
                assertTrue(target.contains(node) || drawn.contains(node), "step " + step + " drew unknown node " + node);
            }
            drawn = next;
        }
    }

    @Test
    void settlesOnTheTargetOnceEverythingIsReady() {
        List<LodNode> drawn = LodSelection.select(0, 0, 8, 32);
        List<LodNode> target = LodSelection.select(9, -6, 8, 32);

        Set<LodNode> result = draw(target, drawn, ALL_READY);

        assertEquals(new HashSet<>(target), result);
    }

    @Test
    void splitAboveTheBaseMaximumKeepsParentUntilEveryChildIsReady() {
        LodNode parent = new LodNode(LodSelection.MAX_LEVEL + 2, 1, -1);
        List<LodNode> children = children(parent);
        LodNode ready = children.get(0);

        Set<LodNode> drawn = draw(children, List.of(parent), node -> node.equals(ready));

        assertEquals(Set.of(parent), drawn);
    }

    @Test
    void mergeAboveTheBaseMaximumKeepsChildrenUntilParentIsReady() {
        LodNode parent = new LodNode(LodSelection.MAX_LEVEL + 3, -2, 0);
        List<LodNode> children = children(parent);

        Set<LodNode> waiting = draw(List.of(parent), children, NONE_READY);
        Set<LodNode> swapped = draw(List.of(parent), children, ALL_READY);

        assertEquals(new HashSet<>(children), waiting);
        assertEquals(Set.of(parent), swapped);
    }

    @Test
    void movingWithExtraLevelsNeverDrawsAChunkTwiceOrUncoversOneThatStaysInRange() {
        int detail = 2, render = 40;
        assertTrue(LodSelection.maxLevel(detail, render, 1) > LodSelection.MAX_LEVEL);
        Random random = new Random(7);
        int px = 0, pz = 0;
        List<LodNode> drawn = LodSelection.select(px, pz, detail, render);

        for (int step = 0; step < 200; step++) {
            px += random.nextInt(9) - 4;
            pz += random.nextInt(9) - 4;
            List<LodNode> target = LodSelection.select(px, pz, detail, render);
            Map<LodNode, Boolean> ready = new HashMap<>();
            Predicate<LodNode> isReady = node -> ready.computeIfAbsent(node, n -> random.nextInt(3) > 0);

            Set<Long> before = coverage(drawn);
            Set<Long> inRange = coverage(target);
            List<LodNode> next = LodTransition.nodesToDraw(target, drawn, isReady);
            Set<Long> after = coverage(next);

            for (long chunk : before) {
                if (inRange.contains(chunk)) {
                    assertTrue(after.contains(chunk), "step " + step + " left a hole at a chunk that was drawn");
                }
            }
            drawn = next;
        }
    }
}

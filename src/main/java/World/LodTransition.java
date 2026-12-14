package World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// Decides which nodes to draw while the LOD selection changes, so no area goes blank while its new meshes
// are built. The old and new selections are cuts of the same quadtree, so their nodes only overlap by nesting.
// Each area is swapped as a whole: the coarsest node there, old or new, groups everything inside it, and
// the group keeps drawing its old nodes until every new node in it is ready.
public final class LodTransition {

    private LodTransition() {
    }

    public static List<LodNode> nodesToDraw(List<LodNode> target, List<LodNode> drawn, Predicate<LodNode> isReady) {
        Set<LodNode> all = new HashSet<>(target);
        all.addAll(drawn);
        // Large render distances add levels above LodSelection.MAX_LEVEL, so look as high as any node goes
        int maxLevel = all.stream().mapToInt(LodNode::level).max().orElse(0);
        Map<LodNode, List<LodNode>> newByGroup = byGroup(target, all, maxLevel);
        Map<LodNode, List<LodNode>> oldByGroup = byGroup(drawn, all, maxLevel);

        List<LodNode> result = new ArrayList<>();
        for (Map.Entry<LodNode, List<LodNode>> group : newByGroup.entrySet()) {
            List<LodNode> newNodes = group.getValue();
            List<LodNode> oldNodes = oldByGroup.getOrDefault(group.getKey(), List.of());
            if (oldNodes.isEmpty()) {
                // Nothing was drawn here, so new nodes can appear one by one without overlapping anything
                newNodes.stream().filter(isReady).forEach(result::add);
            } else if (newNodes.stream().allMatch(isReady)) {
                result.addAll(newNodes);
            } else {
                result.addAll(oldNodes);
            }
        }
        // Old groups with no new nodes have left the render area and are dropped
        return result;
    }

    private static Map<LodNode, List<LodNode>> byGroup(List<LodNode> nodes, Set<LodNode> all, int maxLevel) {
        Map<LodNode, List<LodNode>> groups = new LinkedHashMap<>();
        for (LodNode node : nodes) {
            groups.computeIfAbsent(groupOf(node, all, maxLevel), group -> new ArrayList<>()).add(node);
        }
        return groups;
    }

    // The coarsest node among all that covers this one, the node itself if nothing coarser does
    private static LodNode groupOf(LodNode node, Set<LodNode> all, int maxLevel) {
        LodNode group = node;
        for (int up = 1; node.level() + up <= maxLevel; up++) {
            LodNode ancestor = new LodNode(node.level() + up, node.x() >> up, node.z() >> up);
            if (all.contains(ancestor)) group = ancestor;
        }
        return group;
    }
}

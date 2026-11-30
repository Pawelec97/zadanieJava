package com.pawelec97.catalog.generator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Drzewo kategorii w pamięci (research R6): kilka korzeni, każdy kolejny węzeł dołączany
 * do losowego węzła o głębokości &lt; 6. Losowe dołączanie daje nierówne drzewo — gałęzie
 * różnej szerokości i głębokości, liście na różnych poziomach.
 */
final class CategoryTreeGenerator {

    static final int ROOTS = 8;
    static final int MAX_DEPTH = 6;

    record GenCategory(long id, Long parentId, String name, String path, String fullNamePath,
                       int depth, boolean leaf) {
    }

    private final Random random;
    private final NameGenerator names;

    CategoryTreeGenerator(Random random, NameGenerator names) {
        this.random = random;
        this.names = names;
    }

    List<GenCategory> generate(int count) {
        List<Node> nodes = new ArrayList<>(count);
        List<Node> expandable = new ArrayList<>(count);
        Set<String> rootNames = new HashSet<>();
        for (int i = 0; i < Math.min(ROOTS, count); i++) {
            Node root = new Node(nodes.size() + 1, null, uniqueName(rootNames));
            nodes.add(root);
            expandable.add(root);
        }
        while (nodes.size() < count) {
            Node parent = expandable.get(random.nextInt(expandable.size()));
            Node child = new Node(nodes.size() + 1, parent, uniqueName(parent.childNames));
            parent.hasChildren = true;
            nodes.add(child);
            if (child.depth < MAX_DEPTH) {
                expandable.add(child);
            }
        }
        return nodes.stream()
                .map(n -> new GenCategory(n.id, n.parent == null ? null : n.parent.id, n.name,
                        n.path, n.fullNamePath, n.depth, !n.hasChildren))
                .toList();
    }

    /** Bez powtórzeń wśród rodzeństwa: dwie „Lampy” pod jednym rodzicem byłyby nieczytelne w drzewie. */
    private String uniqueName(Set<String> siblingNames) {
        String name = names.category();
        for (int attempt = 0; attempt < 20 && !siblingNames.add(name); attempt++) {
            name = names.category();
        }
        return name;
    }

    private static final class Node {
        final long id;
        final Node parent;
        final String name;
        final int depth;
        final String path;
        final String fullNamePath;
        final Set<String> childNames = new HashSet<>();
        boolean hasChildren;

        Node(long id, Node parent, String name) {
            this.id = id;
            this.parent = parent;
            this.name = name;
            this.depth = parent == null ? 1 : parent.depth + 1;
            this.path = (parent == null ? "/" : parent.path) + id + "/";
            this.fullNamePath = parent == null ? name : parent.fullNamePath + " > " + name;
        }
    }
}

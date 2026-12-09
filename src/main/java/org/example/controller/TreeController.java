package org.example.controller;

import org.example.api.dto.TreeSnapshotDto;
import org.example.model.Product;
import org.example.service.ProductService;
import org.example.structure.BTreeNode;
import org.example.structure.BTreeStore;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/products")
public class TreeController {
    private final ProductService service;

    public TreeController(ProductService service) { this.service = service; }

    @GetMapping("/tree")
    public TreeSnapshotDto snapshot(@RequestParam(value = "article", required = false) Integer article) {
        if (article != null && article <= 0) throw new IllegalArgumentException("Артикул должен быть положительным");
        BTreeStore<Integer, Product> tree;
        Set<BTreeNode<Integer, Product>> visited;
        if (article == null) {
            tree = service.snapshotTree();
            visited = Set.of();
        } else {
            var search = service.findWithPath(article);
            tree = search.tree();
            visited = search.visited();
        }
        return new TreeSnapshotDto(tree.size(), tree.getStats().getHeight(),
                tree.size() == 0 ? null : toNode(tree.getRoot(), visited));
    }

    private TreeSnapshotDto.Node toNode(BTreeNode<Integer, Product> node,
                                        Set<BTreeNode<Integer, Product>> visited) {
        List<Integer> keys = new ArrayList<>();
        List<TreeSnapshotDto.Node> children = new ArrayList<>();
        for (int i = 0; i < node.getKeyCount(); i++) keys.add(node.getKey(i));
        if (!node.isLeaf()) {
            for (int i = 0; i <= node.getKeyCount(); i++) children.add(toNode(node.getChild(i), visited));
        }
        return new TreeSnapshotDto.Node(keys, children, visited.contains(node));
    }
}

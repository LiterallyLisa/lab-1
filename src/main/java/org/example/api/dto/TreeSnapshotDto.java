package org.example.api.dto;

import java.util.List;

/** Снимок структуры только для визуализации: значения ключей и связи узлов. */
public record TreeSnapshotDto(int size, int height, Node root) {
    public record Node(List<Integer> keys, List<Node> children, boolean highlighted) {
        public int keyCount() { return keys.size(); }
        public Integer key(int index) { return keys.get(index); }
        public Node child(int index) { return children.get(index); }
        // Не JavaBean getter: эти вспомогательные методы не добавляют поля в JSON.
        public boolean leaf() { return children.isEmpty(); }
    }
}

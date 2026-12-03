package org.example.api.dto;

import org.example.structure.TreeStats;

import java.util.List;

public record TreeStatsDto(
        int totalNodes,
        int leafNodes,
        int internalNodes,
        int height,
        int totalKeys,
        double avgKeysPerNode,
        double fillFactor,
        int fullNodes,
        int notFullNodes,
        List<Integer> keysHistogram
) {
    public static TreeStatsDto from(TreeStats stats) {
        int[] histogram = stats.getKeysHistogram();
        return new TreeStatsDto(
                stats.getTotalNodes(),
                stats.getLeafNodes(),
                stats.getInternalNodes(),
                stats.getHeight(),
                stats.getTotalKeys(),
                stats.getAvgKeysPerNode(),
                stats.getFillFactor(),
                stats.getFullNodes(),
                stats.getNotFullNodes(),
                java.util.Arrays.stream(histogram).boxed().toList()
        );
    }
}

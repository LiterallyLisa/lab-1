package org.example.api.dto;

public record ImportResultDto(
        int imported,
        int sourceVersion,
        int currentVersion,
        String migration,
        String message
) {
}

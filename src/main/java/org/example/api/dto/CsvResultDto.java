package org.example.api.dto;

import java.util.List;

public record CsvResultDto(int imported, List<String> errors) { }

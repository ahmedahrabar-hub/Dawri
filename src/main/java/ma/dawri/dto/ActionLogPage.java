package ma.dawri.dto;

import java.util.List;

public record ActionLogPage(List<ActionLogResponse> content, int page, int totalPages, long totalElements) { }

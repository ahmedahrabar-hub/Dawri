package ma.dawri.dto;

import java.time.LocalDate;
import java.util.List;

public record HistoricalStatsResponse(LocalDate date, HeatmapResponse heatmap, Traffic traffic,
                                      WaitComparison waitComparison, List<AgentPerformance> agents) {
    public record Traffic(long ticketsToday, int completedHours, long todayAtCutoff, Double usualAtCutoff,
                          int observedDays) { }

    public record WaitComparison(long samples, Double estimatedSeconds, Double actualSeconds,
                                 Double differenceSeconds) { }

    public record AgentPerformance(Long agentId, String email, long calls, long served, long noShows,
                                   long recalls, long transfers) { }
}

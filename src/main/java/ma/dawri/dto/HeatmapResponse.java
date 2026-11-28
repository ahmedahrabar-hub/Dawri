package ma.dawri.dto;

import java.time.LocalDate;
import java.util.List;

public record HeatmapResponse(LocalDate firstDate, LocalDate lastDate, List<WeekdayTraffic> weekdays) {
    public record WeekdayTraffic(int weekday, int observedDays, List<Double> averageByHour) { }
}

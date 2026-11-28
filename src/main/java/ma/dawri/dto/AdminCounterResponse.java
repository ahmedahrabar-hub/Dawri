package ma.dawri.dto;

import ma.dawri.entity.Counter;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.ServiceType;
import java.util.List;

public record AdminCounterResponse(Long id, int number, boolean active, CounterStatus status, List<Long> serviceIds) {
    public static AdminCounterResponse of(Counter counter) {
        return new AdminCounterResponse(counter.getId(), counter.getNumber(), counter.isActive(), counter.getStatus(),
                counter.getServices().stream().map(ServiceType::getId).sorted().toList());
    }
}

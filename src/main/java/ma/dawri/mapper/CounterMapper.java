package ma.dawri.mapper;

import ma.dawri.dto.CounterResponse;
import ma.dawri.entity.Counter;
import ma.dawri.entity.ServiceType;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Convertit les guichets en DTO. Doit être appelé dans une transaction (services LAZY).
 */
@Component
public class CounterMapper {

    public CounterResponse toResponse(Counter counter) {
        List<String> services = counter.getServices().stream()
                .map(ServiceType::getName)
                .sorted()
                .toList();
        return new CounterResponse(counter.getId(), counter.getNumber(), counter.getStatus(), services);
    }
}

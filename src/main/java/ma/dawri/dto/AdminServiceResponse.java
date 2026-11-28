package ma.dawri.dto;

import ma.dawri.entity.ServiceType;

public record AdminServiceResponse(Long id, String name, String prefix, double avgServiceSeconds, boolean active) {
    public static AdminServiceResponse of(ServiceType service) {
        return new AdminServiceResponse(service.getId(), service.getName(), service.getPrefix(),
                service.getAvgServiceSeconds(), service.isActive());
    }
}

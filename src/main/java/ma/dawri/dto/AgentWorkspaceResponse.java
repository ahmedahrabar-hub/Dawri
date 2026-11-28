package ma.dawri.dto;

import java.util.List;

public record AgentWorkspaceResponse(Long branchId, CounterResponse counter, List<Long> serviceIds) { }

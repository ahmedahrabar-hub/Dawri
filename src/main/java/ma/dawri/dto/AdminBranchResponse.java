package ma.dawri.dto;

import ma.dawri.entity.Branch;
import java.time.LocalTime;

public record AdminBranchResponse(Long id, String name, String address, LocalTime openingTime,
                                  LocalTime closingTime, boolean active) {
    public static AdminBranchResponse of(Branch branch) {
        return new AdminBranchResponse(branch.getId(), branch.getName(), branch.getAddress(),
                branch.getOpeningTime(), branch.getClosingTime(), branch.isActive());
    }
}

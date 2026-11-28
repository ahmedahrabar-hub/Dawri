package ma.dawri.dto;

import ma.dawri.entity.ActionType;
import java.util.List;

public record ActionLogOptions(List<AdminBranchResponse> branches, List<ComptePersonnel> users, List<ActionType> actions) { }

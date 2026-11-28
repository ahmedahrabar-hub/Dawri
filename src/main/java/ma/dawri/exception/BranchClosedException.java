package ma.dawri.exception;

public class BranchClosedException extends BusinessRuleException {
    public BranchClosedException() {
        super("L'agence est fermée à cette date");
    }
}

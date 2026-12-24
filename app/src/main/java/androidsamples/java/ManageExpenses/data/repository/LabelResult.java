package androidsamples.java.ManageExpenses.data.repository;

/** What became of saving a category or a type. */
public enum LabelResult {
    SAVED,
    /** The name is blank. */
    NAME_MISSING,
    /** Another one has this name; upper and lower case do not make a difference. */
    NAME_TAKEN,
    /** It has been deleted. */
    GONE
}

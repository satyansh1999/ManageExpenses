package androidsamples.java.ManageExpenses.data.model;

/** How much a tag is used, to tell the user before it is deleted or merged. */
public final class TagUses {
    /** Without those in the trash. */
    public final int expenses;
    public final int inTrash;
    public final int recurring;
    public final int searches;

    public TagUses(int expenses, int inTrash, int recurring, int searches) {
        this.expenses = expenses;
        this.inTrash = inTrash;
        this.recurring = recurring;
        this.searches = searches;
    }
}

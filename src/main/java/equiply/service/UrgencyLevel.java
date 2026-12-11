package equiply.service;

/**
 * The four urgency levels a reservation request can be assigned, based on
 * its stated academic purpose. Level 1 is the MOST urgent and is always
 * served before any lower level (see ReservationPriority).
 *
 * This enum only defines the levels themselves (rank + display label).
 * The RULES that decide which level a given purpose maps to live in
 * UrgencyClassifier, so the mapping stays in exactly one place and is
 * easy to find/modify.
 */
public enum UrgencyLevel {

    // rank 1 = served first
    CRITICAL(1, "Critical"),
    HIGH(2, "High"),
    MODERATE(3, "Moderate"),
    LOW(4, "Low");

    private final int rank;
    private final String label;

    UrgencyLevel(int rank, String label) {
        this.rank = rank;
        this.label = label;
    }

    public int getRank() { return rank; }

    public String getLabel() { return label; }

    // Short code shown in tables and receipts: "P1" .. "P4".
    public String getCode() { return "P" + rank; }

    // Full display text, e.g. "P1 - Critical".
    public String getDisplayName() { return getCode() + " - " + label; }

    // Looks a level up by its numeric rank (1-4). Falls back to LOW for
    // any out-of-range value so a corrupted/unexpected rank never crashes
    // the GUI - it is just treated as the least urgent.
    public static UrgencyLevel fromRank(int rank) {
        for (UrgencyLevel level : values()) {
            if (level.rank == rank) {
                return level;
            }
        }
        return LOW;
    }
}

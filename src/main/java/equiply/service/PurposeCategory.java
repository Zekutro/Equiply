package equiply.service;

/**
 * The selectable reservation purposes (Phase 2, Part 2). The purpose the
 * user picks decides the DEFAULT urgency level - the user never picks an
 * urgency level directly, so nobody can simply "give themselves" P1.
 * Only an administrator can later correct a classification, and that
 * change is recorded (ReservationService.overrideUrgency).
 *
 *   P1 Critical : thesis/capstone defense, major examination, major school event
 *   P2 High     : school presentation, laboratory activity (graded practicals / lab
 *                 assessments). An administrator can raise a presentation to P1 when
 *                 it is a major academic presentation, or raise a project with an
 *                 imminent deadline to P2.
 *   P3 Moderate : academic project, homework/assignment, organization activity
 *   P4 Low      : practice/rehearsal, other
 */
public enum PurposeCategory {

    THESIS_DEFENSE("Thesis/Capstone Defense", UrgencyLevel.CRITICAL),
    MAJOR_EXAM("Major Examination", UrgencyLevel.CRITICAL),
    SCHOOL_PRESENTATION("School Presentation", UrgencyLevel.HIGH),
    MAJOR_EVENT("Major School Event", UrgencyLevel.CRITICAL),
    LAB_ACTIVITY("Laboratory Activity", UrgencyLevel.HIGH),
    ACADEMIC_PROJECT("Academic Project", UrgencyLevel.MODERATE),
    HOMEWORK("Homework/Assignment", UrgencyLevel.MODERATE),
    ORGANIZATION_ACTIVITY("Organization Activity", UrgencyLevel.MODERATE),
    PRACTICE("Practice/Rehearsal", UrgencyLevel.LOW),
    OTHER("Other", UrgencyLevel.LOW);

    private final String label;
    private final UrgencyLevel defaultUrgency;

    PurposeCategory(String label, UrgencyLevel defaultUrgency) {
        this.label = label;
        this.defaultUrgency = defaultUrgency;
    }

    public String getLabel() { return label; }

    public UrgencyLevel getDefaultUrgency() { return defaultUrgency; }

    // Purposes that default to P1 or are "Other" must be explained in the
    // comments field, so an administrator has something to review.
    public boolean requiresComments() {
        return defaultUrgency == UrgencyLevel.CRITICAL || this == OTHER;
    }

    // Finds a category by its label (case-insensitive); null if none matches.
    public static PurposeCategory fromLabel(String text) {
        if (text == null) {
            return null;
        }
        for (PurposeCategory c : values()) {
            if (c.label.equalsIgnoreCase(text.trim())) {
                return c;
            }
        }
        return null;
    }

    // The labels in display order, for a ComboBox.
    public static String[] labels() {
        PurposeCategory[] all = values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].label;
        }
        return labels;
    }

    @Override
    public String toString() { return label; }
}

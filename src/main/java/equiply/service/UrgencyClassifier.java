package equiply.service;

import java.util.Locale;

/**
 * THE single, centralized rule table that decides a reservation's urgency
 * level from its stated academic purpose text. Keeping every keyword rule
 * in this one class (rather than scattered across controllers/services)
 * means the priority rules can be reviewed or changed in one place.
 *
 * Classification is a simple, explainable KEYWORD MATCH over the purpose
 * text, checked from most urgent to least urgent and returning on the
 * first match. If nothing matches, the request defaults to the lowest
 * urgency level (LOW) rather than being rejected - every purpose text
 * must resolve to exactly one of the four levels.
 *
 *   Time complexity: O(k), k = number of keywords checked (a small,
 *                     fixed constant) -> effectively O(1) per request.
 */
public class UrgencyClassifier {

    // Level 1 - CRITICAL: formal academic milestones with a fixed,
    // non-negotiable date (you cannot "reschedule" a thesis defense).
    private static final String[] CRITICAL_KEYWORDS = {
            "thesis defense", "thesis", "dissertation", "defense",
            "examination", "final exam", "exam", "board exam"
    };

    // Level 2 - HIGH: graded, scheduled academic deliverables.
    private static final String[] HIGH_KEYWORDS = {
            "presentation", "capstone", "deadline", "official requirement",
            "academic requirement", "demo day", "panel"
    };

    // Level 3 - MODERATE: ordinary coursework and group work.
    private static final String[] MODERATE_KEYWORDS = {
            "class project", "group project", "coursework", "assignment",
            "laboratory", "lab activity", "project", "research"
    };

    // Level 4 - LOW: anything else, including explicit practice/personal use.
    // (No keyword list needed - this is simply the default.)

    // Returns the matched UrgencyLevel for the given purpose text. Never
    // returns null; an empty/blank purpose is treated as LOW urgency.
    public static UrgencyLevel classify(String purposeText) {
        if (purposeText == null || purposeText.trim().isEmpty()) {
            return UrgencyLevel.LOW;
        }
        String purpose = purposeText.toLowerCase(Locale.ENGLISH);

        if (containsAny(purpose, CRITICAL_KEYWORDS)) {
            return UrgencyLevel.CRITICAL;
        }
        if (containsAny(purpose, HIGH_KEYWORDS)) {
            return UrgencyLevel.HIGH;
        }
        if (containsAny(purpose, MODERATE_KEYWORDS)) {
            return UrgencyLevel.MODERATE;
        }
        return UrgencyLevel.LOW;
    }

    private static boolean containsAny(String haystack, String[] keywords) {
        for (String keyword : keywords) {
            if (haystack.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}

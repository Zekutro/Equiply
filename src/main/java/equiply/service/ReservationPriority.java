package equiply.service;

import equiply.model.Reservation;

import java.time.LocalDateTime;
import java.util.Comparator;

/**
 * The ordering rules used by the four-level pending-request
 * java.util.PriorityQueue (see DataStore.pendingRequests). The request
 * that compares as "smaller" is served FIRST. Rules are applied in this
 * order; the next rule is only used when the previous one is a tie:
 *
 *   1. URGENCY LEVEL (primary)    Reservation.getPriorityRank() - 1 is the
 *                                 most urgent (see UrgencyLevel /
 *                                 UrgencyClassifier), 4 is the least.
 *                                 Lower rank is served first.
 *   2. REQUEST TIMESTAMP (secondary)   If both requests have the same
 *                                      urgency level, the one submitted
 *                                      EARLIER (smaller submittedAt) is
 *                                      served first.
 *   3. SUBMISSION ORDER (tie-break)    Two requests can never share the
 *                                      exact same submittedAt instant in
 *                                      practice, but submissionOrder (a
 *                                      strictly increasing counter) is
 *                                      kept as a final, guaranteed-unique
 *                                      tie-break so the ordering is always
 *                                      fully deterministic.
 *
 * PriorityQueue costs: add O(log n), peek O(1), poll O(log n),
 * remove(Object) O(n).
 */
public class ReservationPriority implements Comparator<Reservation> {

    @Override
    public int compare(Reservation a, Reservation b) {
        // Rule 1: urgency level rank (1 = most urgent)
        int byUrgency = Integer.compare(a.getPriorityRank(), b.getPriorityRank());
        if (byUrgency != 0) {
            return byUrgency;
        }
        // Rule 2: earlier submission timestamp first
        LocalDateTime submittedA = a.getSubmittedAt();
        LocalDateTime submittedB = b.getSubmittedAt();
        if (submittedA != null && submittedB != null) {
            int byTimestamp = submittedA.compareTo(submittedB);
            if (byTimestamp != 0) {
                return byTimestamp;
            }
        } else if (submittedA != null) {
            return -1; // a has a recorded timestamp, b does not -> a goes first
        } else if (submittedB != null) {
            return 1;
        }
        // Rule 3: final deterministic tie-break
        return Long.compare(a.getSubmissionOrder(), b.getSubmissionOrder());
    }
}

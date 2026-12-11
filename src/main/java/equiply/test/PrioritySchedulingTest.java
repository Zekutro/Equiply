package equiply.test;

import equiply.model.Reservation;
import equiply.service.ReservationPriority;
import equiply.service.UrgencyClassifier;
import equiply.service.UrgencyLevel;
import equiply.util.ValidationResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.PriorityQueue;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/**
 * Tests the FOUR-LEVEL urgency-based priority scheduler required by the
 * Phase 1 system-logic update:
 *
 *   1. UrgencyClassifier   - purpose text -> one of 4 UrgencyLevel values
 *   2. ReservationPriority - the java.util.PriorityQueue comparator:
 *                            urgency rank (primary), submission timestamp
 *                            (secondary), submission order (tie-break)
 *   3. DataStore            - the overall PriorityQueue<Reservation> PLUS
 *                            the four per-level SimpleQueue<Reservation>
 *                            FIFO buckets it keeps in sync with it
 *
 * Reservation conflict detection has been REMOVED (Phase 1, Part 1), so
 * this class no longer tests any overlap/conflict rule.
 */
public class PrioritySchedulingTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    private static Reservation built(int rank, LocalDateTime submittedAt, long order) {
        Reservation r = new Reservation("x", "Projector", "2030-01-01", "9:00 AM", "2030-01-01", "11:59 PM", "p", "Pending");
        r.setPriorityRank(rank);
        r.setSubmittedAt(submittedAt);
        r.setSubmissionOrder(order);
        return r;
    }

    public static void run() {
        section("Urgency classification (purpose text -> one of 4 levels)");
        classification();

        section("Priority comparator (urgency rank, then timestamp, then submission order)");
        comparator();

        section("The four urgency levels are tracked as separate FIFO queues in DataStore");
        perLevelQueues();

        section("Priority queue in the application (Admin 'Process Next')");
        processNext();

        section("Priority queue stays consistent with other actions");
        consistency();
    }

    // ---------------------------------------------------------------
    // UrgencyClassifier: every purpose text must resolve to exactly one
    // of the four levels, checked most-urgent-first.
    // ---------------------------------------------------------------
    private static void classification() {
        check("\"Thesis Defense\" classifies as CRITICAL (U1)",
                UrgencyClassifier.classify("Thesis Defense") == UrgencyLevel.CRITICAL);
        check("\"Final Exam\" classifies as CRITICAL (U1)",
                UrgencyClassifier.classify("Final Exam tomorrow") == UrgencyLevel.CRITICAL);
        check("\"Class Presentation\" classifies as HIGH (U2)",
                UrgencyClassifier.classify("Class Presentation") == UrgencyLevel.HIGH);
        check("\"Capstone demo day\" classifies as HIGH (U2)",
                UrgencyClassifier.classify("Capstone demo day") == UrgencyLevel.HIGH);
        check("\"Class Project\" classifies as MODERATE (U3)",
                UrgencyClassifier.classify("Class Project requirement") == UrgencyLevel.MODERATE);
        check("\"Laboratory activity\" classifies as MODERATE (U3)",
                UrgencyClassifier.classify("Laboratory activity") == UrgencyLevel.MODERATE);
        check("\"Just practicing\" classifies as LOW (U4, default)",
                UrgencyClassifier.classify("Just practicing") == UrgencyLevel.LOW);
        check("an empty/blank purpose defaults to LOW (U4)",
                UrgencyClassifier.classify("   ") == UrgencyLevel.LOW && UrgencyClassifier.classify(null) == UrgencyLevel.LOW);
        check("classification is case-insensitive",
                UrgencyClassifier.classify("THESIS DEFENSE") == UrgencyLevel.CRITICAL);
        check("the most urgent matching keyword wins even if a lower one also appears",
                UrgencyClassifier.classify("Practice session before my thesis defense") == UrgencyLevel.CRITICAL);

        check("UrgencyLevel ranks run 1 (most urgent) to 4 (least urgent)",
                UrgencyLevel.CRITICAL.getRank() == 1 && UrgencyLevel.HIGH.getRank() == 2
                        && UrgencyLevel.MODERATE.getRank() == 3 && UrgencyLevel.LOW.getRank() == 4);
        check("fromRank(1) returns CRITICAL, fromRank(4) returns LOW",
                UrgencyLevel.fromRank(1) == UrgencyLevel.CRITICAL && UrgencyLevel.fromRank(4) == UrgencyLevel.LOW);
        check("an out-of-range rank safely falls back to LOW",
                UrgencyLevel.fromRank(99) == UrgencyLevel.LOW);
    }

    // ---------------------------------------------------------------
    // ReservationPriority: the Comparator driving the single overall
    // java.util.PriorityQueue<Reservation>.
    // ---------------------------------------------------------------
    private static void comparator() {
        LocalDateTime t1 = LocalDateTime.of(2026, 1, 1, 9, 0);
        LocalDateTime t2 = LocalDateTime.of(2026, 1, 1, 10, 0);
        LocalDateTime t3 = LocalDateTime.of(2026, 1, 2, 9, 0);

        PriorityQueue<Reservation> pq = new PriorityQueue<>(11, new ReservationPriority());
        Reservation lowEarly = built(4, t1, 1);          // U4, submitted first
        Reservation criticalLate = built(1, t3, 2);      // U1, submitted later
        Reservation highSameTime = built(2, t2, 3);
        Reservation highEarlierTieBreak = built(2, t2, 4); // same rank+timestamp as above, later order

        pq.add(lowEarly);
        pq.add(highEarlierTieBreak);
        pq.add(criticalLate);
        pq.add(highSameTime);

        check("rule 1: CRITICAL (U1) comes out first even though it was submitted last",
                pq.poll() == criticalLate);
        check("rule 2: among equal rank, the earlier submission timestamp comes next",
                pq.poll() == highSameTime);
        check("rule 3: with equal rank AND equal timestamp, the lower submission order wins the tie",
                pq.poll() == highEarlierTieBreak);
        check("the least urgent request comes out last", pq.poll() == lowEarly);
        check("the queue is then empty", pq.poll() == null);

        Reservation noTimestamp = built(2, null, 5);
        Reservation withTimestamp = built(2, t1, 6);
        check("a request with a recorded timestamp is served before one with none (same rank)",
                new ReservationPriority().compare(withTimestamp, noTimestamp) < 0);
    }

    // ---------------------------------------------------------------
    // DataStore keeps one SimpleQueue<Reservation> per urgency level
    // (1-4) in sync with the overall PriorityQueue.
    // ---------------------------------------------------------------
    private static void perLevelQueues() {
        fresh();
        reservations.createReservation(student, "Projector", day(10), "9:00 AM", day(10), "10:00 AM", "Thesis Defense");
        reservations.createReservation(faculty, "Sound System", day(10), "9:00 AM", day(10), "10:00 AM", "Class Presentation");
        reservations.createReservation(student, "PC - 12", day(10), "9:00 AM", day(10), "10:00 AM", "Just practicing");

        check("one pending request sits in the U1 (CRITICAL) queue", ds.getPendingCountAtLevel(1) == 1);
        check("one pending request sits in the U2 (HIGH) queue", ds.getPendingCountAtLevel(2) == 1);
        check("no pending request sits in the U3 (MODERATE) queue", ds.getPendingCountAtLevel(3) == 0);
        check("one pending request sits in the U4 (LOW) queue", ds.getPendingCountAtLevel(4) == 1);
        check("an out-of-range level reports zero rather than erroring", ds.getPendingCountAtLevel(0) == 0 && ds.getPendingCountAtLevel(5) == 0);
    }

    private static void processNext() {
        fresh();
        Reservation s1 = reserve(student, "Projector", 20, "9:00 AM", "10:00 AM"); // default purpose -> LOW (U4)
        Reservation f1 = reservations.createReservation(faculty, "Sound System", day(20), "9:00 AM", day(20), "10:00 AM", "Thesis Defense"); // U1
        check("student request defaults to U4 (Practice / General Use)", s1.getPriorityRank() == 4);
        check("faculty request classifies as P1 (Critical)", f1.getPriorityRank() == 1);
        check("priority label is readable", f1.getPriorityLabel().equals("P1 - Critical"));

        ArrayList<Reservation> order = ds.getPendingInPriorityOrder();
        check("pending list shows the MOST URGENT request first, although it was submitted second",
                order.size() == 2 && order.get(0) == f1 && order.get(1) == s1);
        check("looking at the priority order does not remove anything", ds.getPendingInPriorityOrder().size() == 2);

        ValidationResult p1 = reservations.processNextRequest();
        check("Process Next succeeds", p1.isValid());
        check("it approved the MOST URGENT (thesis defense) request", f1.getStatus().equals("Approved") && s1.getStatus().equals("Pending"));
        check("the result message names the request", p1.getMessage().contains(f1.getReservationId()));
        ValidationResult p2 = reservations.processNextRequest();
        check("the next call approves the remaining (lower-urgency) request", p2.isValid() && s1.getStatus().equals("Approved"));
        check("with the queue empty, Process Next reports no pending requests", !reservations.processNextRequest().isValid());
    }

    private static void consistency() {
        fresh();
        Reservation a = reserve(student, "Projector", 20, "9:00 AM", "10:00 AM");
        Reservation b = reserve(student, "Sound System", 21, "9:00 AM", "10:00 AM");
        Reservation c = reserve(student, "PC - 12", 22, "9:00 AM", "10:00 AM");
        reservations.reject(a);
        check("a rejected request leaves the queue (and its level bucket)",
                ds.getPendingInPriorityOrder().size() == 2 && ds.peekNextPendingRequest() == b);
        check("the U4 level count drops as requests leave the queue", ds.getPendingCountAtLevel(4) == 2);
        reservations.cancelReservation(b);
        check("a cancelled request leaves the queue", ds.peekNextPendingRequest() == c);
        reservations.approve(c);
        check("an approved request leaves the queue", ds.peekNextPendingRequest() == null);
        check("the U4 level bucket is now empty", ds.getPendingCountAtLevel(4) == 0);
        reservations.undoLastAction(); // c: Approved -> Pending
        check("undoing the approval puts the request back in BOTH the overall queue and its level bucket",
                ds.peekNextPendingRequest() == c && ds.getPendingCountAtLevel(4) == 1);

        fresh();
        Reservation d = reserve(student, "Projector", 20, "9:00 AM", "10:00 AM");
        reservations.processNextRequest();
        check("processed request is no longer in the queue", ds.peekNextPendingRequest() == null);
        reservations.undoLastAction();
        check("undoing Process Next puts the request back, and it can be processed again",
                d.getStatus().equals("Pending") && reservations.processNextRequest().isValid() && d.getStatus().equals("Approved"));
    }
}

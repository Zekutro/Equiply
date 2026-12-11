package equiply.test;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Reservation;
import equiply.model.User;
import equiply.service.AvailabilityService;
import equiply.service.BorrowingService;
import equiply.service.EquipmentService;
import equiply.service.MaintenanceService;
import equiply.service.QrService;
import equiply.service.QrTransactionService;
import equiply.service.ReportService;
import equiply.service.NotificationService;
import equiply.service.ReservationService;

import java.time.LocalDate;

/**
 * Gives every test a clean start: fresh() throws away all data, re-seeds
 * the sample records, and creates new service objects. Seeded equipment:
 * Projector (3 units), PC - 12 (1 unit), Sound System (2 units).
 */
public class TestFixture {

    public static DataStore ds;
    public static ReservationService reservations;
    public static BorrowingService borrowing;
    public static NotificationService notifications;
    public static AvailabilityService availability;
    public static EquipmentService equipment;
    public static User student;
    public static User faculty;
    public static User admin;
    public static User technician;
    public static MaintenanceService maintenance;
    public static QrService qr;
    public static QrTransactionService qrTx;
    public static ReportService reports;

    public static void fresh() {
        fresh(false);
    }

    // withFullCatalog = true starts from the full 24-item sample catalog instead of the 3-item seed.
    public static void fresh(boolean withFullCatalog) {
        DataStore.resetForTesting(withFullCatalog);
        ds = DataStore.getInstance();
        reservations = new ReservationService();
        borrowing = new BorrowingService();
        notifications = new NotificationService();
        availability = new AvailabilityService();
        equipment = new EquipmentService();
        student = ds.findUserByEmail("student1@cit.edu");
        faculty = ds.findUserByEmail("faculty1@cit.edu");
        admin = ds.findUserByEmail("admin1@cit.edu");
        technician = ds.findUserByEmail("maintenance1@cit.edu");
        maintenance = new MaintenanceService();
        qr = new QrService();
        qrTx = new QrTransactionService();
        reports = new ReportService();
    }

    public static LocalDate day(int offsetFromToday) {
        return LocalDate.now().plusDays(offsetFromToday);
    }

    // Creates a Pending reservation on a single day (offset days from today).
    public static Reservation reserve(User who, String equipmentName, int dayOffset, String start, String end) {
        return reservations.createReservation(who, equipmentName, day(dayOffset), start,
                day(dayOffset), end, "Test purpose");
    }

    // Creates and approves a reservation.
    public static Reservation approved(User who, String equipmentName, int dayOffset, String start, String end) {
        Reservation r = reserve(who, equipmentName, dayOffset, start, end);
        reservations.approve(r);
        return r;
    }

    // Adds a loan directly (so tests can control the due date).
    public static BorrowingRecord addLoan(String equipmentId, String equipmentName, User borrower,
                                          int dueOffsetDays, String status) {
        BorrowingRecord b = new BorrowingRecord(equipmentName, borrower.getName(),
                day(-10).toString(), day(dueOffsetDays).toString(), status);
        b.setEquipmentId(equipmentId);
        b.setBorrowerId(borrower.getUserId());
        ds.addBorrowingRecord(b);
        return b;
    }
}

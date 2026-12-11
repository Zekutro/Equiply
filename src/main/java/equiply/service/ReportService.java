package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.MaintenanceRequest;
import equiply.model.Reservation;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/**
 * Administrative reports. Every report is computed from the stored records
 * (reservations, borrowing records, maintenance requests, equipment), never from
 * hard-coded sample rows. With MySQL active, refreshFromDatabase() first reloads the
 * caches from the database so the report reflects what is actually stored.
 *
 * Filters (any may be null/blank = no filter): date range, equipment ID, status, category.
 * Each report is a ReportTable that can be shown in a TableView, printed as text,
 * or exported to CSV (opens in Excel).
 */
public class ReportService {

    /** The filters shared by all reports. */
    public static class Filter {
        public LocalDate from;        // inclusive
        public LocalDate to;          // inclusive
        public String equipmentId;
        public String status;
        public String category;

        public Filter() { }
        public Filter(LocalDate from, LocalDate to, String equipmentId, String status, String category) {
            this.from = from;
            this.to = to;
            this.equipmentId = equipmentId;
            this.status = status;
            this.category = category;
        }

        boolean dateOk(LocalDate d) {
            if (d == null) {
                return from == null && to == null;
            }
            return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to));
        }

        boolean equipmentOk(String id) {
            return blank(equipmentId) || equipmentId.equalsIgnoreCase(id);
        }

        boolean statusOk(String s) {
            return blank(status) || EquipmentService.ALL.equalsIgnoreCase(status) || status.equalsIgnoreCase(s);
        }

        boolean categoryOk(String c) {
            return blank(category) || EquipmentService.ALL.equalsIgnoreCase(category) || category.equalsIgnoreCase(c);
        }

        private static boolean blank(String s) {
            return s == null || s.trim().isEmpty();
        }
    }

    /** A report: a title, column headings and rows of text. */
    public static class ReportTable {
        private final String title;
        private final List<String> headers;
        private final List<List<String>> rows = new ArrayList<>();

        public ReportTable(String title, String... headers) {
            this.title = title;
            this.headers = Arrays.asList(headers);
        }

        void add(String... cells) { rows.add(Arrays.asList(cells)); }

        public String getTitle() { return title; }
        public List<String> getHeaders() { return headers; }
        public List<List<String>> getRows() { return rows; }
        public int size() { return rows.size(); }

        public String toCsv() {
            StringBuilder sb = new StringBuilder();
            appendCsvRow(sb, headers);
            for (List<String> row : rows) {
                appendCsvRow(sb, row);
            }
            return sb.toString();
        }

        private static void appendCsvRow(StringBuilder sb, List<String> cells) {
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) sb.append(',');
                String c = cells.get(i) == null ? "" : cells.get(i);
                sb.append('"').append(c.replace("\"", "\"\"")).append('"');
            }
            sb.append("\r\n");
        }

        // Plain text for printing / a text area (columns joined with " | ").
        public String toText() {
            StringBuilder sb = new StringBuilder(title).append('\n');
            sb.append(String.join(" | ", headers)).append('\n');
            for (List<String> row : rows) {
                sb.append(String.join(" | ", row)).append('\n');
            }
            sb.append(rows.size()).append(" row(s)\n");
            return sb.toString();
        }
    }

    private final DataStore dataStore;
    private final AvailabilityService availability;

    public ReportService() {
        this.dataStore = DataStore.getInstance();
        this.availability = new AvailabilityService();
    }

    // With MySQL active: reload everything from the database first (reports use stored data).
    public void refreshFromDatabase() {
        dataStore.refreshFromDatabase();
    }

    // ---------------------- Reports ----------------------

    // 1. Inventory summary (one row per equipment item).
    public ReportTable inventorySummary(Filter f) {
        availability.refreshAll();
        ReportTable t = new ReportTable("Equipment Inventory Summary", "ID", "Name", "Category", "Quantity",
                "Condition", "Location", "Status", "Ready", "Reserved", "Borrowed");
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (f.equipmentOk(e.getEquipmentId()) && f.categoryOk(e.getCategory()) && f.statusOk(e.getAvailabilityStatus())) {
                t.add(e.getEquipmentId(), e.getName(), e.getCategory(), String.valueOf(e.getQuantity()),
                        e.getCondition(), e.getLocation(), e.getAvailabilityStatus(),
                        String.valueOf(e.getAvailableCount()), String.valueOf(e.getReservedCount()),
                        String.valueOf(e.getBorrowedCount()));
            }
        }
        return t;
    }

    // 2. Available vs borrowed (unit counts per item + a TOTAL row).
    public ReportTable availableVsBorrowed(Filter f) {
        availability.refreshAll();
        ReportTable t = new ReportTable("Available vs Borrowed Equipment", "ID", "Name", "Category", "Total units",
                "Ready", "Reserved", "Borrowed", "Status");
        int total = 0, ready = 0, reserved = 0, borrowed = 0;
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (f.equipmentOk(e.getEquipmentId()) && f.categoryOk(e.getCategory()) && f.statusOk(e.getAvailabilityStatus())) {
                t.add(e.getEquipmentId(), e.getName(), e.getCategory(), String.valueOf(e.getQuantity()),
                        String.valueOf(e.getAvailableCount()), String.valueOf(e.getReservedCount()),
                        String.valueOf(e.getBorrowedCount()), e.getAvailabilityStatus());
                total += e.getQuantity();
                ready += e.getAvailableCount();
                reserved += e.getReservedCount();
                borrowed += e.getBorrowedCount();
            }
        }
        t.add("TOTAL", "", "", String.valueOf(total), String.valueOf(ready), String.valueOf(reserved),
                String.valueOf(borrowed), "");
        return t;
    }

    // 3 + 4. Reservation records (filter status = Pending / Approved / Rejected ... for the
    // approved/rejected/pending views). Date filter applies to the reservation (pick-up) date.
    public ReportTable reservations(Filter f) {
        ReportTable t = new ReportTable("Reservation Records", "ID", "Equipment ID", "Equipment", "Requester",
                "Purpose", "Urgency", "Pick-up", "Return", "Status", "Decided by", "Submitted");
        for (Reservation r : dataStore.getReservationsRaw()) {
            if (reservationMatches(r, f)) {
                t.add(r.getReservationId(), r.getEquipmentId(), r.getEquipmentName(),
                        r.getRequesterName() + " (" + r.getRequesterId() + ")",
                        r.getPurposeCategory() == null ? r.getPurpose() : r.getPurposeCategory(),
                        r.getPriorityLabel(), r.getReservationDate() + " " + r.getStartTime(),
                        r.getReturnDate() + " " + r.getEndTime(), r.getStatus(),
                        r.getDecidedByName() == null ? "-" : r.getDecidedByName(),
                        r.getSubmittedAt() == null ? "" : r.getSubmittedAt().toString().replace('T', ' '));
            }
        }
        return t;
    }

    private boolean reservationMatches(Reservation r, Filter f) {
        return f.equipmentOk(r.getEquipmentId()) && f.statusOk(r.getStatus())
                && f.categoryOk(categoryOf(r.getEquipmentId())) && f.dateOk(parseDate(r.getReservationDate()));
    }

    // Counts of reservations by status (Pending / Approved / Rejected / ...), as a small report.
    public ReportTable requestStatusSummary(Filter f) {
        HashMap<String, Integer> counts = new HashMap<>();
        for (Reservation r : dataStore.getReservationsRaw()) {
            Filter noStatus = new Filter(f.from, f.to, f.equipmentId, null, f.category);
            if (reservationMatches(r, noStatus)) {
                counts.merge(r.getStatus(), 1, Integer::sum);
            }
        }
        ReportTable t = new ReportTable("Reservation Requests by Status", "Status", "Count");
        for (String status : new String[] {"Pending", "Approved", "Rejected", "Cancelled", "Checked Out", "Completed"}) {
            t.add(status, String.valueOf(counts.getOrDefault(status, 0)));
        }
        return t;
    }

    // 5. Borrowing and return transactions. Status filter: Borrowed / Returned / Overdue.
    // Date filter applies to the checkout date.
    public ReportTable transactions(Filter f, LocalDateTime now) {
        ReportTable t = new ReportTable("Borrowing and Return Transactions", "ID", "Equipment ID", "Equipment",
                "Borrower", "Checked out", "Checked out by", "Expected return", "Returned", "Returned to",
                "Condition at return", "Status");
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (transactionMatches(b, f, now)) {
                t.add(b.getBorrowingId(), b.getEquipmentId(), b.getEquipmentName(),
                        b.getBorrowerName() + " (" + b.getBorrowerId() + ")",
                        b.getCheckedOutAt() == null ? b.getDateBorrowed() : text(b.getCheckedOutAt()),
                        orDash(b.getCheckedOutByName()),
                        b.getExpectedReturn() + " " + b.getExpectedReturnTime(),
                        b.getReturnedAt() == null ? orDash(b.getDateReturned()) : text(b.getReturnedAt()),
                        orDash(b.getReturnedByName()), orDash(b.getReturnCondition()),
                        statusAt(b, now));
            }
        }
        return t;
    }

    private boolean transactionMatches(BorrowingRecord b, Filter f, LocalDateTime now) {
        return f.equipmentOk(b.getEquipmentId()) && f.categoryOk(categoryOf(b.getEquipmentId()))
                && f.statusOk(statusAt(b, now)) && f.dateOk(parseDate(b.getDateBorrowed()));
    }

    // 6. Overdue equipment (still out, past its expected return date/time).
    public ReportTable overdue(Filter f, LocalDateTime now) {
        ReportTable t = new ReportTable("Overdue Equipment", "Borrowing ID", "Equipment ID", "Equipment", "Borrower",
                "Expected return", "Hours overdue");
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (b.isOverdueAt(now) && f.equipmentOk(b.getEquipmentId()) && f.categoryOk(categoryOf(b.getEquipmentId()))
                    && f.dateOk(parseDate(b.getDateBorrowed()))) {
                long hours = Duration.between(b.getExpectedReturnDateTime(), now).toHours();
                t.add(b.getBorrowingId(), b.getEquipmentId(), b.getEquipmentName(),
                        b.getBorrowerName() + " (" + b.getBorrowerId() + ")",
                        b.getExpectedReturn() + " " + b.getExpectedReturnTime(), String.valueOf(hours));
            }
        }
        return t;
    }

    // 7. Maintenance history. Status filter: Pending / In Progress / Completed / Cleared / Cancelled.
    // Date filter applies to the report date.
    public ReportTable maintenanceHistory(Filter f) {
        ReportTable t = new ReportTable("Equipment Maintenance History", "Request", "Equipment ID", "Equipment",
                "Issue", "Reported by", "Reported", "Status", "Assigned to", "Repair details", "Condition after", "Cleared");
        for (MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (f.equipmentOk(m.getEquipmentId()) && f.statusOk(m.getStatus())
                    && f.categoryOk(categoryOf(m.getEquipmentId())) && f.dateOk(m.getReportedAt().toLocalDate())) {
                t.add(m.getRequestId(), m.getEquipmentId(), m.getEquipmentName(), m.getIssue(),
                        m.getReportedByName(), text(m.getReportedAt()), m.getStatus(),
                        orDash(m.getAssignedToName()), orDash(m.getRepairDetails()), orDash(m.getConditionAfter()),
                        m.getClearedAt() == null ? "-" : text(m.getClearedAt()) + " by " + m.getClearedByName());
            }
        }
        return t;
    }

    // 8. Equipment usage summary: how often each item was reserved and borrowed, and total hours
    // borrowed, tallied with HashMaps keyed by equipment ID (one pass over each record list).
    public ReportTable usageSummary(Filter f, LocalDateTime now) {
        HashMap<String, Integer> reservedCount = new HashMap<>();
        HashMap<String, Integer> borrowedCount = new HashMap<>();
        HashMap<String, Long> borrowedMinutes = new HashMap<>();
        for (Reservation r : dataStore.getReservationsRaw()) {
            if (f.dateOk(parseDate(r.getReservationDate()))) {
                reservedCount.merge(r.getEquipmentId(), 1, Integer::sum);
            }
        }
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (f.dateOk(parseDate(b.getDateBorrowed()))) {
                borrowedCount.merge(b.getEquipmentId(), 1, Integer::sum);
                LocalDateTime out = b.getCheckedOutAt();
                if (out == null) {
                    LocalDate d = parseDate(b.getDateBorrowed());
                    out = d == null ? null : d.atStartOfDay();
                }
                LocalDateTime in = b.getReturnedAt() != null ? b.getReturnedAt()
                        : ("Borrowed".equals(b.getStatus()) ? now : null);
                if (out != null && in != null && in.isAfter(out)) {
                    borrowedMinutes.merge(b.getEquipmentId(), Duration.between(out, in).toMinutes(), Long::sum);
                }
            }
        }
        ArrayList<Equipment> items = new ArrayList<>();
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (f.equipmentOk(e.getEquipmentId()) && f.categoryOk(e.getCategory())) {
                items.add(e);
            }
        }
        // most-borrowed first, then most-reserved, then ID
        items.sort((a, b) -> {
            int byBorrow = Integer.compare(borrowedCount.getOrDefault(b.getEquipmentId(), 0),
                    borrowedCount.getOrDefault(a.getEquipmentId(), 0));
            if (byBorrow != 0) return byBorrow;
            int byReserve = Integer.compare(reservedCount.getOrDefault(b.getEquipmentId(), 0),
                    reservedCount.getOrDefault(a.getEquipmentId(), 0));
            return byReserve != 0 ? byReserve : a.getEquipmentId().compareTo(b.getEquipmentId());
        });
        ReportTable t = new ReportTable("Equipment Usage Summary", "ID", "Name", "Category", "Times reserved",
                "Times borrowed", "Hours borrowed");
        for (Equipment e : items) {
            long minutes = borrowedMinutes.getOrDefault(e.getEquipmentId(), 0L);
            t.add(e.getEquipmentId(), e.getName(), e.getCategory(),
                    String.valueOf(reservedCount.getOrDefault(e.getEquipmentId(), 0)),
                    String.valueOf(borrowedCount.getOrDefault(e.getEquipmentId(), 0)),
                    String.format("%.1f", minutes / 60.0));
        }
        return t;
    }

    // ---------------------- Export ----------------------

    // Writes the report as a UTF-8 CSV file (with a byte-order mark so Excel reads it correctly).
    public void exportCsv(ReportTable table, File file) throws IOException {
        Files.write(file.toPath(), ("﻿" + table.toCsv()).getBytes(StandardCharsets.UTF_8));
    }

    // ---------------------- helpers ----------------------

    private String statusAt(BorrowingRecord b, LocalDateTime now) {
        return b.isOverdueAt(now) ? "Overdue" : b.getStatus();
    }

    private String categoryOf(String equipmentId) {
        Equipment e = dataStore.findEquipmentById(equipmentId);
        return e == null ? "" : e.getCategory();
    }

    private static LocalDate parseDate(String text) {
        try {
            return text == null ? null : LocalDate.parse(text);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String text(LocalDateTime t) {
        return t.withNano(0).toString().replace('T', ' ');
    }

    private static String orDash(String s) {
        return s == null || s.isEmpty() ? "-" : s;
    }
}

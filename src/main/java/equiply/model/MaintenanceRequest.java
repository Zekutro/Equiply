package equiply.model;

import java.time.LocalDateTime;

/**
 * A maintenance (repair) request for one piece of equipment.
 *
 * Status life cycle:
 *   Pending -> In Progress -> Completed -> Cleared
 *   (Completed = repair finished; Cleared = inspected and released for use.
 *    The equipment goes back to Ready ONLY at "Cleared".)
 *   Pending/In Progress -> Cancelled
 */
public class MaintenanceRequest {

    public static final String PENDING = "Pending";
    public static final String IN_PROGRESS = "In Progress";
    public static final String COMPLETED = "Completed";
    public static final String CLEARED = "Cleared";
    public static final String CANCELLED = "Cancelled";

    private String requestId;
    private String equipmentId;
    private String assetId;           // optional specific unit asset ID (e.g. "EQ004-03")
    private String equipmentName;
    private String reportedById;
    private String reportedByName;
    private String issue;             // short issue title
    private String description;       // details
    private LocalDateTime reportedAt;
    private String status = PENDING;
    private String assignedToId;      // maintenance staff member, null until assigned/started
    private String assignedToName;
    private String progressNotes = ""; // running log of progress updates
    private String repairDetails;     // what was done (set on completion)
    private String conditionAfter;    // Good / Fair / Poor after the repair
    private LocalDateTime completedAt;
    private String clearedById;
    private String clearedByName;
    private LocalDateTime clearedAt;

    public MaintenanceRequest(String equipmentId, String equipmentName, String reportedById,
                               String reportedByName, String issue, String description,
                               LocalDateTime reportedAt) {
        this.equipmentId = equipmentId;
        this.equipmentName = equipmentName;
        this.reportedById = reportedById;
        this.reportedByName = reportedByName;
        this.issue = issue;
        this.description = description == null ? "" : description;
        this.reportedAt = reportedAt;
    }

    // Still open = the equipment must stay out of service.
    public boolean isOpen() {
        return PENDING.equals(status) || IN_PROGRESS.equals(status) || COMPLETED.equals(status);
    }

    public String getRequestId() { return requestId; }
    public void setRequestId(String v) { this.requestId = v; }
    public String getEquipmentId() { return equipmentId; }
    public String getAssetId() { return assetId; }
    public void setAssetId(String v) { this.assetId = v; }
    public String getEquipmentName() { return equipmentName; }
    public String getReportedById() { return reportedById; }
    public String getReportedByName() { return reportedByName; }
    public String getIssue() { return issue; }
    public String getDescription() { return description; }
    public LocalDateTime getReportedAt() { return reportedAt; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public String getAssignedToId() { return assignedToId; }
    public void setAssignedToId(String v) { this.assignedToId = v; }
    public String getAssignedToName() { return assignedToName; }
    public void setAssignedToName(String v) { this.assignedToName = v; }
    public String getProgressNotes() { return progressNotes; }
    public void setProgressNotes(String v) { this.progressNotes = v == null ? "" : v; }
    public String getRepairDetails() { return repairDetails; }
    public void setRepairDetails(String v) { this.repairDetails = v; }
    public String getConditionAfter() { return conditionAfter; }
    public void setConditionAfter(String v) { this.conditionAfter = v; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime v) { this.completedAt = v; }
    public String getClearedById() { return clearedById; }
    public void setClearedById(String v) { this.clearedById = v; }
    public String getClearedByName() { return clearedByName; }
    public void setClearedByName(String v) { this.clearedByName = v; }
    public LocalDateTime getClearedAt() { return clearedAt; }
    public void setClearedAt(LocalDateTime v) { this.clearedAt = v; }

    @Override
    public String toString() {
        return requestId + ": " + equipmentName + " - " + issue + " [" + status + "]";
    }
}

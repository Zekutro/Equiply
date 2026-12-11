# Equiply — Campus Equipment Scheduling and Inventory Management System

**Equiply** is a mobile-first JavaFX application designed for university campus equipment scheduling, two-level inventory tracking, priority-based reservation management, QR-verified borrowing and returns, per-unit maintenance tracking, digital PDF borrowing receipts, and operational reporting.

Developed for **CIT10333P — Data Structures and Algorithms** at the **College of Information and Technology, University of Negros Occidental–Recoletos, Inc.** by Jesus III M. Caña, Zoey Cyrene D. Ga, and Clint Roy D. Mariquit.

---

## Key Features

- **Role-Based Mobile Interface (21 Screens):** Tailored mobile-first `420×820` layouts with a unified bottom navigation bar for **Students**, **Faculty**, **Administrators**, and **Maintenance Personnel**.
- **Authentication & Account Security:** Salted `PBKDF2WithHmacSHA256` password hashing (`PasswordUtil`), token-based *Keep Me Logged In* sessions (`SessionStore`), strict account-based role enforcement, profile editing, password recovery alerts, and administrator-only user account management.
- **Two-Level Equipment Inventory:** Tracks both categorical **Catalog IDs** (24 equipment types, e.g., `EQ004`) and unique physical **Unit Asset IDs** (117 physical units, e.g., `EQ004-01`–`EQ004-10`) with live availability counts.
- **Four-Level Priority Reservation Queue (P1–P4):** Maps 10 `PurposeCategory` options to P1 Critical, P2 High, P3 Moderate, and P4 Low using Java's `PriorityQueue` paired with four FIFO `SimpleQueue` tiers (`pendingByLevel[1..4]`), LIFO `SimpleStack` admin undo, and synchronized capacity-aware approval validation (`ReservationService.approve()`).
- **Two-Step QR Code Scanning & Confirmation:** Pure-Java QR generation (`EQUIPLY:<AssetID>`) with camera scanning (optional ZXing + Webcam-Capture) and manual ID lookup fallback. Scanning only populates a confirmation preview—no checkout or return executes until an administrator explicitly taps **APPROVE**.
- **Borrowing Records & PDF Receipts:** Binds each checkout to its exact physical `asset_id` and automatically generates a unique 1:1 `BorrowingReceipt` (`RCPT-<BorrowingID>`) exportable as a formatted A4 PDF-1.4 document (`PdfExporter`).
- **Per-Unit Maintenance & Availability:** Isolates individual damaged units (`Under Maintenance`) while keeping healthy units of the same equipment type `Ready`, with immediate availability restoration on `clearForUse()`.
- **In-App Notifications & Background Monitor:** Deduplicated alerts (`HashSet` + DB `UNIQUE` constraint) with a 5-minute daemon monitor for due-soon (24h) and overdue loans.
- **Search, Sort & Reports:** O(1) `HashMap` lookup for Catalog/Asset IDs, case-insensitive Linear Search, early-exit Bubble Sort, and 8 live operational reports with CSV and PDF export.

---

## Data Structures and Algorithms

| Category | Implemented Components |
|---|---|
| **Custom Structures (`equiply.structures`)** | `DynamicArray` (initial capacity 4), `SinglyLinkedList` (borrowing history), `SimpleStack` (LIFO admin undo), `SimpleQueue` (4 per-tier FIFO queues) |
| **Java Collections (`DataStore`)** | `PriorityQueue<Reservation>` (`ReservationPriority`), 7 `HashMap` indexes (`usersByEmail`, `equipmentById`, `unitByAssetId`, `unitsByEquipmentId`, `reservationById`, `notificationsByUser`, `maintenanceById`), `HashSet<String>` (`sentNotificationKeys`), `ArrayList` |
| **Core Algorithms** | Hash-fast-path Linear Search, Early-Exit Bubble Sort, Per-Unit Availability Calculation, Overdue Detection, Two-Stage Reservation Validation & Synchronized Capacity-Aware Approval, Borrowing Status Counting |

---

## Prerequisites

- **Java Development Kit (JDK):** JDK 21 (JDK 17+ compatible)
- **JavaFX SDK:** JavaFX 21 (`javafx-controls`, `javafx-fxml`) — [Gluon JavaFX](https://gluonhq.com/products/javafx/)
- **MySQL 8 (Optional):** The app persists to MySQL when reachable and automatically falls back to a pre-seeded in-memory campus catalog (24 equipment types / 117 units) when offline.
- **Optional Camera QR Libraries:** `com.google.zxing:core:3.5.3` and `com.github.sarxos:webcam-capture:0.3.12` (manual equipment/unit ID lookup works without them).

---

## Database Setup (Optional — MySQL 8)

1. Start your MySQL server (e.g., MySQL Service or XAMPP).
2. Create the database and load the schema from `src/main/resources/db/schema.sql`:
   ```sql
   CREATE DATABASE IF NOT EXISTS equiply CHARACTER SET utf8mb4;
   USE equiply;
   SOURCE src/main/resources/db/schema.sql;
   ```
3. Configure connection settings if different from defaults (`localhost:3306/equiply`, user `root`, blank password) using JVM properties (`-Dequiply.db.host=...`, `-Dequiply.db.port=...`, `-Dequiply.db.name=...`, `-Dequiply.db.user=...`, `-Dequiply.db.password=...`) or `EQUIPLY_DB_*` environment variables.
4. To force standalone offline mode without connecting to MySQL, pass `-Dequiply.offline=true`.

---

## Running the Application

### Option 1: IntelliJ IDEA
1. Open the `project` folder in IntelliJ IDEA.
2. Ensure **JDK 21** is selected as the Project SDK and add the **JavaFX 21 SDK `lib`** folder as a library (or import via Maven `pom.xml`).
3. Mark `src/main/java` as **Sources Root** and `src/main/resources` as **Resources Root**.
4. Create a Run Configuration for `equiply.Main` and add VM options:
   ```text
   --module-path "C:\path\to\javafx-sdk-21\lib" --add-modules javafx.controls,javafx.fxml
   ```
5. Click **Run**.

### Option 2: Command Line (Windows PowerShell)
From inside the `project` directory:
```powershell
$jfx = "C:\path\to\javafx-sdk-21\lib"

# Compile
javac --module-path $jfx --add-modules javafx.controls,javafx.fxml -d out (Get-ChildItem -Recurse src\main\java -Filter *.java).FullName
Copy-Item -Recurse -Force src\main\resources\* out\

# Run (add "-Dequiply.offline=true" to force offline mode)
java --module-path $jfx --add-modules javafx.controls,javafx.fxml -cp "out;mysql-connector-j-8.3.0.jar" equiply.Main
```

---

## Running Automated Tests

Run the full logic-layer and regression test suite (`603` assertions across `15` test classes):
```powershell
java "-Dequiply.offline=true" -cp out equiply.test.RunAllTests
```
*(Omit `-Dequiply.offline=true` and include `mysql-connector-j-8.3.0.jar` on the classpath to also execute the live MySQL round-trip test.)*

---

## Demo Accounts

| Role | Email | Password |
|---|---|---|
| **Student** | `student1@cit.edu` | `pass123` |
| **Faculty** | `faculty1@cit.edu` | `pass123` |
| **Administrator** | `admin1@cit.edu` | `pass123` |
| **Maintenance Personnel** | `maintenance1@cit.edu` | `pass123` |

---

## Project Structure

```text
project/
├── pom.xml
├── README.md
└── src/main/
    ├── java/equiply/
    │   ├── Main.java               # JavaFX entry point, taskbar icon, session restore
    │   ├── controller/             # 21 mobile FXML screen controllers
    │   ├── data/                   # DataStore singleton & SampleCatalog
    │   ├── db/                     # ConnectionManager, DbConfig, 8 JDBC DAOs
    │   ├── model/                  # User, Equipment, EquipmentUnit, Reservation, BorrowingRecord, BorrowingReceipt, MaintenanceRequest, Notification
    │   ├── qr/                     # Pure-Java QR code encoder & image renderer
    │   ├── scan/                   # CameraQrScanner (optional ZXing + Webcam-Capture)
    │   ├── service/                # Equipment, Reservation, Borrowing, Maintenance, Notification, Report, User, Availability, QR services
    │   ├── structures/             # DynamicArray, SinglyLinkedList, SimpleStack, SimpleQueue
    │   ├── test/                   # RunAllTests (15 runnable test suites)
    │   └── util/                   # AppShell, UiHelper, SceneManager, PasswordUtil, SessionStore, PdfExporter, GuiUtil
    └── resources/
        ├── db/schema.sql           # Complete MySQL 8 database schema
        ├── fxml/                   # 21 mobile-first FXML views
        ├── images/equiply-icon.png # Application taskbar & window icon
        └── styles.css / equiply.css
```

-- ============================================================
-- EQUIPLY - MySQL schema
-- ============================================================
-- Run this once against an empty MySQL database (e.g.
--   mysql -u root -p -e "CREATE DATABASE equiply CHARACTER SET utf8mb4;"
--   mysql -u root -p equiply < schema.sql
-- ) before starting the application in MySQL-backed mode. See
-- README.md "How to configure MySQL" for full setup steps.
--
-- Matches the Java model classes field-for-field:
--   User            -> users
--   Equipment       -> equipment
--   Reservation     -> reservations
--   BorrowingRecord -> borrowing_records
--   (Phase 2) MaintenanceRequest -> maintenance_requests, Notification -> notifications,
--             UrgencyChange -> urgency_changes
-- ============================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ------------------------------------------------------------
-- users
-- Stores every account and its ROLE (Student, Faculty, Administrator, Maintenance).
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id     VARCHAR(16)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    email       VARCHAR(160) NOT NULL,
    password    VARCHAR(255) NOT NULL,
    role        ENUM('Student', 'Faculty', 'Administrator', 'Maintenance') NOT NULL,
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_email (email),
    KEY idx_users_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- equipment
-- One row per registered equipment type. "quantity" is the total number
-- of units owned; availability (ready/reserved/borrowed counts) is always
-- DERIVED at runtime from reservations/borrowing_records, so it is NOT
-- stored here. qr_code is the unique QR identifier ("EQUIPLY:" + equipment_id)
-- encoded in the equipment's QR image.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS equipment (
    equipment_id VARCHAR(16)  NOT NULL,
    name         VARCHAR(120) NOT NULL,
    category     VARCHAR(80)  NOT NULL,
    quantity     INT NOT NULL CHECK (quantity >= 0),
    location     VARCHAR(160) NOT NULL,
    `condition`  ENUM('Good', 'Fair', 'Poor', 'Under Maintenance') NOT NULL DEFAULT 'Good',
    status       ENUM('Available', 'Unavailable') NOT NULL DEFAULT 'Available',
    description  VARCHAR(500) NOT NULL DEFAULT '',
    qr_code      VARCHAR(40)  NULL,
    PRIMARY KEY (equipment_id),
    UNIQUE KEY uq_equipment_qr (qr_code),
    KEY idx_equipment_name (name),
    KEY idx_equipment_category (category),
    KEY idx_equipment_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- equipment_units
-- One row per individual physical asset belonging to an equipment
-- catalog/type record (e.g. EQ004-01 .. EQ004-10 for EQ004).
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS equipment_units (
    asset_id     VARCHAR(24) NOT NULL,
    equipment_id VARCHAR(16) NOT NULL,
    unit_number  INT NOT NULL CHECK (unit_number >= 1),
    `condition`  ENUM('Good', 'Fair', 'Poor', 'Under Maintenance') NOT NULL DEFAULT 'Good',
    status       ENUM('Ready', 'Borrowed', 'Under Maintenance', 'Unavailable') NOT NULL DEFAULT 'Ready',
    qr_code      VARCHAR(48) NULL,
    PRIMARY KEY (asset_id),
    UNIQUE KEY uq_equipment_units_qr (qr_code),
    UNIQUE KEY uq_equipment_unit_num (equipment_id, unit_number),
    CONSTRAINT fk_units_equipment FOREIGN KEY (equipment_id)
        REFERENCES equipment(equipment_id) ON DELETE CASCADE ON UPDATE CASCADE,
    KEY idx_units_equipment (equipment_id),
    KEY idx_units_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- reservations
-- urgency_rank (1-4 = P1-P4) / submitted_at drive the four-level priority
-- scheduler. start_time/end_time are real TIME columns. decided_* record
-- which administrator approved/rejected the request and when.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS reservations (
    reservation_id   VARCHAR(16)  NOT NULL,
    requester_id     VARCHAR(16)  NOT NULL,
    requester_name   VARCHAR(120) NOT NULL,
    requester_role   VARCHAR(40)  NOT NULL,
    equipment_id     VARCHAR(16)  NOT NULL,
    equipment_name   VARCHAR(120) NOT NULL,
    reservation_date DATE NOT NULL,
    start_time       TIME NOT NULL,
    return_date      DATE NOT NULL,
    end_time         TIME NOT NULL,
    purpose          VARCHAR(500) NOT NULL,
    purpose_category VARCHAR(60)  NULL,
    comments         VARCHAR(1000) NOT NULL DEFAULT '',
    status           ENUM('Pending', 'Approved', 'Rejected', 'Cancelled', 'Checked Out', 'Completed')
                     NOT NULL DEFAULT 'Pending',
    urgency_rank     TINYINT NOT NULL CHECK (urgency_rank BETWEEN 1 AND 4),
    urgency_label    VARCHAR(80) NOT NULL,
    submission_order BIGINT NOT NULL,
    submitted_at     DATETIME NOT NULL,
    decided_by_id    VARCHAR(16)  NULL,
    decided_by_name  VARCHAR(120) NULL,
    decided_at       DATETIME NULL,
    PRIMARY KEY (reservation_id),
    CONSTRAINT fk_reservations_requester FOREIGN KEY (requester_id)
        REFERENCES users(user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_reservations_equipment FOREIGN KEY (equipment_id)
        REFERENCES equipment(equipment_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_reservations_decider FOREIGN KEY (decided_by_id)
        REFERENCES users(user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    KEY idx_reservations_status (status),
    KEY idx_reservations_equipment (equipment_id),
    KEY idx_reservations_requester (requester_id),
    KEY idx_reservations_priority (status, urgency_rank, submitted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- urgency_changes: audit trail of administrator corrections to P1-P4.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS urgency_changes (
    change_id       INT NOT NULL AUTO_INCREMENT,
    reservation_id  VARCHAR(16)  NOT NULL,
    old_rank        TINYINT NOT NULL,
    new_rank        TINYINT NOT NULL,
    changed_by_id   VARCHAR(16)  NOT NULL,
    changed_by_name VARCHAR(120) NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    changed_at      DATETIME NOT NULL,
    PRIMARY KEY (change_id),
    CONSTRAINT fk_urgency_reservation FOREIGN KEY (reservation_id)
        REFERENCES reservations(reservation_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_urgency_admin FOREIGN KEY (changed_by_id)
        REFERENCES users(user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    KEY idx_urgency_reservation (reservation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- borrowing_records (checkouts and returns)
-- reservation_id is NULL for a walk-in loan not tied to any reservation.
-- checked_out_* / returned_* record the exact time and the administrator
-- who approved each QR transaction; return_condition is what the admin
-- recorded at inspection (Good, Fair, Needs Maintenance).
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS borrowing_records (
    borrowing_id         VARCHAR(16)  NOT NULL,
    equipment_id         VARCHAR(16)  NOT NULL,
    asset_id             VARCHAR(24)  NULL,
    equipment_name       VARCHAR(120) NOT NULL,
    borrower_id          VARCHAR(16)  NOT NULL,
    borrower_name        VARCHAR(120) NOT NULL,
    reservation_id       VARCHAR(16)  NULL,
    date_borrowed        DATE NOT NULL,
    expected_return      DATE NOT NULL,
    expected_return_time TIME NULL,
    date_returned        DATE NULL,
    status               ENUM('Borrowed', 'Returned') NOT NULL DEFAULT 'Borrowed',
    checked_out_at       DATETIME NULL,
    checked_out_by_id    VARCHAR(16)  NULL,
    checked_out_by_name  VARCHAR(120) NULL,
    returned_at          DATETIME NULL,
    returned_by_id       VARCHAR(16)  NULL,
    returned_by_name     VARCHAR(120) NULL,
    return_condition     VARCHAR(40)  NULL,
    PRIMARY KEY (borrowing_id),
    CONSTRAINT fk_borrowing_equipment FOREIGN KEY (equipment_id)
        REFERENCES equipment(equipment_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_borrowing_asset FOREIGN KEY (asset_id)
        REFERENCES equipment_units(asset_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_borrowing_borrower FOREIGN KEY (borrower_id)
        REFERENCES users(user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_borrowing_reservation FOREIGN KEY (reservation_id)
        REFERENCES reservations(reservation_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_borrowing_out_by FOREIGN KEY (checked_out_by_id)
        REFERENCES users(user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_borrowing_in_by FOREIGN KEY (returned_by_id)
        REFERENCES users(user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    KEY idx_borrowing_status (status),
    KEY idx_borrowing_equipment (equipment_id),
    KEY idx_borrowing_asset (asset_id),
    KEY idx_borrowing_borrower (borrower_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- maintenance_requests (history is never deleted)
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS maintenance_requests (
    request_id       VARCHAR(16)  NOT NULL,
    equipment_id     VARCHAR(16)  NOT NULL,
    asset_id         VARCHAR(24)  NULL,
    equipment_name   VARCHAR(120) NOT NULL,
    reported_by_id   VARCHAR(16)  NOT NULL,
    reported_by_name VARCHAR(120) NOT NULL,
    issue            VARCHAR(160) NOT NULL,
    description      VARCHAR(1000) NOT NULL DEFAULT '',
    reported_at      DATETIME NOT NULL,
    status           ENUM('Pending', 'In Progress', 'Completed', 'Cleared', 'Cancelled') NOT NULL DEFAULT 'Pending',
    assigned_to_id   VARCHAR(16)  NULL,
    assigned_to_name VARCHAR(120) NULL,
    progress_notes   TEXT NULL,
    repair_details   VARCHAR(1000) NULL,
    condition_after  VARCHAR(40)  NULL,
    completed_at     DATETIME NULL,
    cleared_by_id    VARCHAR(16)  NULL,
    cleared_by_name  VARCHAR(120) NULL,
    cleared_at       DATETIME NULL,
    PRIMARY KEY (request_id),
    CONSTRAINT fk_maint_equipment FOREIGN KEY (equipment_id)
        REFERENCES equipment(equipment_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_maint_asset FOREIGN KEY (asset_id)
        REFERENCES equipment_units(asset_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_reporter FOREIGN KEY (reported_by_id)
        REFERENCES users(user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_maint_assignee FOREIGN KEY (assigned_to_id)
        REFERENCES users(user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    KEY idx_maint_status (status),
    KEY idx_maint_equipment (equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------------------------------------------------------------
-- notifications (in-app only - no SMS/email is sent).
-- UNIQUE (recipient_id, event_key) stops the same event notifying the same
-- user twice; NULL event_keys (ad-hoc messages) are not constrained.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    notification_id VARCHAR(16)  NOT NULL,
    recipient_id    VARCHAR(16)  NOT NULL,
    type            VARCHAR(40)  NOT NULL,
    message         VARCHAR(1000) NOT NULL,
    created_at      DATETIME NOT NULL,
    is_read         TINYINT(1) NOT NULL DEFAULT 0,
    event_key       VARCHAR(120) NULL,
    PRIMARY KEY (notification_id),
    UNIQUE KEY uq_notification_event (recipient_id, event_key),
    CONSTRAINT fk_notification_user FOREIGN KEY (recipient_id)
        REFERENCES users(user_id) ON DELETE CASCADE ON UPDATE CASCADE,
    KEY idx_notification_unread (recipient_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET FOREIGN_KEY_CHECKS = 1;

-- ------------------------------------------------------------
-- Seed data (same records DataStore uses offline). INSERT IGNORE means
-- re-running this script never duplicates rows.
-- ------------------------------------------------------------
INSERT IGNORE INTO users (user_id, name, email, password, role) VALUES
    ('U001', 'Matt Ramos', 'student1@cit.edu', 'pass123', 'Student'),
    ('U002', 'Stefan Salvatore', 'faculty1@cit.edu', 'pass123', 'Faculty'),
    ('U003', 'Admin User', 'admin1@cit.edu', 'pass123', 'Administrator'),
    ('U004', 'Mario Technician', 'maintenance1@cit.edu', 'pass123', 'Maintenance');

INSERT IGNORE INTO equipment (equipment_id, name, category, quantity, location, `condition`, status, description, qr_code) VALUES
    ('EQ001', 'Projector', 'Projectors & Presentation', 3, 'Multimedia Laboratory', 'Good', 'Available', 'Epson EB-X49 XGA projector, 3600 lumens, HDMI/VGA input, with carrying case.', 'EQUIPLY:EQ001'),
    ('EQ002', 'PC - 12', 'Computers & Laptops', 1, 'Computer Lab 2', 'Fair', 'Available', 'Desktop PC, Core i5, 8 GB RAM, 256 GB SSD, with monitor, keyboard and mouse.', 'EQUIPLY:EQ002'),
    ('EQ003', 'Sound System', 'Speakers & Sound Systems', 2, 'AV Room', 'Good', 'Available', 'Portable PA sound system, 2 x 12-inch speakers, 4-channel mixer, wireless receiver.', 'EQUIPLY:EQ003'),
    ('EQ004', 'Laptop - Dell Latitude 3420', 'Computers & Laptops', 10, 'IT Equipment Room', 'Good', 'Available', '14-inch laptop, Core i5, 16 GB RAM, 512 GB SSD, Windows 11, charger included.', 'EQUIPLY:EQ004'),
    ('EQ005', 'Laptop - Lenovo ThinkPad E14', 'Computers & Laptops', 6, 'IT Equipment Room', 'Fair', 'Available', '14-inch laptop, Ryzen 5, 8 GB RAM, 256 GB SSD, charger included.', 'EQUIPLY:EQ005'),
    ('EQ006', 'Tablet - iPad 9th Gen', 'Computers & Laptops', 4, 'IT Equipment Room', 'Good', 'Available', '10.2-inch tablet, 64 GB, with Apple Pencil and protective case.', 'EQUIPLY:EQ006'),
    ('EQ007', 'DSLR Camera - Canon EOS 90D', 'Cameras & Photography', 3, 'Media Room', 'Good', 'Available', '32.5 MP DSLR with 18-135 mm lens, two batteries, charger and 64 GB SD card.', 'EQUIPLY:EQ007'),
    ('EQ008', 'Mirrorless Camera - Sony A6400', 'Cameras & Photography', 2, 'Media Room', 'Good', 'Available', '24.2 MP mirrorless camera with 16-50 mm kit lens, 2 batteries and SD card.', 'EQUIPLY:EQ008'),
    ('EQ009', 'Action Camera - GoPro Hero 11', 'Cameras & Photography', 2, 'Media Room', 'Fair', 'Available', '5.3K action camera with waterproof housing, mounts and a spare battery.', 'EQUIPLY:EQ009'),
    ('EQ010', 'Wireless Handheld Microphone - Shure SM58', 'Microphones & Audio', 6, 'AV Room', 'Good', 'Available', 'Handheld wireless microphone set with receiver and 2 AA batteries per unit.', 'EQUIPLY:EQ010'),
    ('EQ011', 'Lavalier Microphone Kit - Rode Wireless GO', 'Microphones & Audio', 3, 'Media Room', 'Good', 'Available', 'Clip-on wireless lavalier set (transmitter + receiver), USB-C charging.', 'EQUIPLY:EQ011'),
    ('EQ012', 'Audio Interface - Focusrite Scarlett 2i2', 'Microphones & Audio', 2, 'Media Room', 'Good', 'Available', '2-in/2-out USB audio interface for recording, with USB cable.', 'EQUIPLY:EQ012'),
    ('EQ013', 'Projector - BenQ MS550', 'Projectors & Presentation', 4, 'Multimedia Laboratory', 'Good', 'Available', 'SVGA projector, 3600 lumens, HDMI/VGA, remote control and power cable.', 'EQUIPLY:EQ013'),
    ('EQ014', 'Projector Screen - 100 inch', 'Projectors & Presentation', 3, 'Multimedia Laboratory', 'Good', 'Available', 'Tripod-stand projection screen, 100-inch diagonal, 4:3.', 'EQUIPLY:EQ014'),
    ('EQ015', 'Wireless Presenter - Logitech R400', 'Projectors & Presentation', 8, 'Multimedia Laboratory', 'Fair', 'Available', 'Wireless slide clicker with laser pointer and USB receiver.', 'EQUIPLY:EQ015'),
    ('EQ016', 'Bluetooth Speaker - JBL PartyBox 110', 'Speakers & Sound Systems', 3, 'AV Room', 'Good', 'Available', '160 W portable party speaker, Bluetooth/USB/AUX, rechargeable battery.', 'EQUIPLY:EQ016'),
    ('EQ017', 'Powered Speaker - Yamaha HS8', 'Speakers & Sound Systems', 2, 'Media Room', 'Good', 'Available', '8-inch powered studio monitor speaker (sold per piece), XLR/TRS input.', 'EQUIPLY:EQ017'),
    ('EQ018', 'Camera Tripod - Manfrotto Compact', 'Tripods & Lighting', 6, 'Media Room', 'Good', 'Available', 'Aluminium tripod, 3-way head, quick-release plate, carry bag.', 'EQUIPLY:EQ018'),
    ('EQ019', 'LED Panel Light - Godox LED64', 'Tripods & Lighting', 5, 'Media Room', 'Good', 'Available', 'On-camera LED video light with dimmer, battery and charger.', 'EQUIPLY:EQ019'),
    ('EQ020', 'Softbox Lighting Kit', 'Tripods & Lighting', 2, 'Media Room', 'Fair', 'Available', '2 x 50x70 cm softboxes with stands and daylight bulbs.', 'EQUIPLY:EQ020'),
    ('EQ021', 'Digital Microscope - Olympus CX23', 'Laboratory Equipment', 8, 'Science Laboratory', 'Good', 'Available', 'Binocular compound microscope, 4x/10x/40x objectives, LED illumination.', 'EQUIPLY:EQ021'),
    ('EQ022', 'Digital Multimeter - Fluke 117', 'Laboratory Equipment', 10, 'Electronics Laboratory', 'Good', 'Available', 'True-RMS digital multimeter with test leads and carrying pouch.', 'EQUIPLY:EQ022'),
    ('EQ023', 'HDMI Cable 10 m', 'Cables & Accessories', 12, 'IT Equipment Room', 'Good', 'Available', '10-metre High-Speed HDMI cable, 4K capable.', 'EQUIPLY:EQ023'),
    ('EQ024', 'USB-C Multiport Adapter', 'Cables & Accessories', 10, 'IT Equipment Room', 'Good', 'Available', 'USB-C hub: HDMI, VGA, 2 x USB-A, SD card reader, 100 W pass-through charging.', 'EQUIPLY:EQ024');

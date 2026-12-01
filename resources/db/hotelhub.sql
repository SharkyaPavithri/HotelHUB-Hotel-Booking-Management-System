-- HotelHUB hotel booking database
-- Rebuilds the hotelhub schema: tables, keys, constraints, overlap rules, views, and reference data.
--
-- Load (this drops and recreates the database):
--   mysql -u root -p < "src/main/resources/db/hotelhub.sql"
--
-- Authentication lives on UserAccount (BCrypt or Argon2 hash only).
-- Customer is the guest profile linked one-to-one to a Customer user.
-- ConfirmedRoomStay and ConfirmedEventSlot are maintained by triggers.
-- MySQL cannot read the table a trigger is firing on, so those tables hold
-- the spans used to reject overlapping confirmed rooms and events.

DROP DATABASE IF EXISTS hotelhub;
CREATE DATABASE hotelhub
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
USE hotelhub;

-- ---------------------------------------------------------------------------
-- Identity and access
-- ---------------------------------------------------------------------------

CREATE TABLE Role (
  RoleID INT NOT NULL AUTO_INCREMENT,
  RoleName VARCHAR(50) NOT NULL,
  Description VARCHAR(255) NOT NULL,
  PRIMARY KEY (RoleID),
  UNIQUE KEY uq_role_name (RoleName)
) ENGINE=InnoDB;

CREATE TABLE UserAccount (
  UserID INT NOT NULL AUTO_INCREMENT,
  RoleID INT NOT NULL,
  FullName VARCHAR(150) NOT NULL,
  Email VARCHAR(150) NOT NULL,
  Username VARCHAR(80) NOT NULL,
  PasswordHash VARCHAR(255) NOT NULL COMMENT 'BCrypt or Argon2 hash. Never store a plain-text password.',
  Phone VARCHAR(30) NULL,
  AccountStatus ENUM('Active', 'Inactive', 'Locked') NOT NULL DEFAULT 'Active',
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (UserID),
  UNIQUE KEY uq_user_email (Email),
  UNIQUE KEY uq_user_username (Username),
  KEY idx_user_role (RoleID),
  CONSTRAINT fk_user_role FOREIGN KEY (RoleID) REFERENCES Role (RoleID),
  CONSTRAINT chk_user_name CHECK (CHAR_LENGTH(TRIM(FullName)) > 0),
  CONSTRAINT chk_user_email CHECK (Email LIKE '%_@_%._%'),
  CONSTRAINT chk_user_username CHECK (CHAR_LENGTH(Username) >= 3),
  CONSTRAINT chk_user_password_hash CHECK (CHAR_LENGTH(PasswordHash) >= 60)
) ENGINE=InnoDB;

CREATE TABLE Customer (
  CustomerID INT NOT NULL AUTO_INCREMENT,
  UserID INT NOT NULL,
  Address VARCHAR(255) NULL,
  ImagePath VARCHAR(500) NULL,
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (CustomerID),
  UNIQUE KEY uq_customer_user (UserID),
  CONSTRAINT fk_customer_user FOREIGN KEY (UserID) REFERENCES UserAccount (UserID)
) ENGINE=InnoDB;

CREATE TABLE HotelPolicy (
  PolicyID INT NOT NULL AUTO_INCREMENT,
  PolicyKey VARCHAR(80) NOT NULL,
  PolicyValue VARCHAR(255) NOT NULL,
  Description VARCHAR(255) NOT NULL,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UpdatedByUserID INT NULL,
  PRIMARY KEY (PolicyID),
  UNIQUE KEY uq_policy_key (PolicyKey),
  CONSTRAINT fk_policy_user FOREIGN KEY (UpdatedByUserID) REFERENCES UserAccount (UserID) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Rooms
-- ---------------------------------------------------------------------------

CREATE TABLE RoomType (
  RoomTypeID INT NOT NULL AUTO_INCREMENT,
  TypeName VARCHAR(80) NOT NULL,
  Description VARCHAR(255) NULL,
  BasePrice DECIMAL(10, 2) NOT NULL,
  DefaultCapacity INT NOT NULL,
  PRIMARY KEY (RoomTypeID),
  UNIQUE KEY uq_room_type_name (TypeName),
  CONSTRAINT chk_room_type_price CHECK (BasePrice >= 0),
  CONSTRAINT chk_room_type_capacity CHECK (DefaultCapacity > 0)
) ENGINE=InnoDB;

CREATE TABLE Room (
  RoomID INT NOT NULL AUTO_INCREMENT,
  RoomTypeID INT NOT NULL,
  RoomNumber VARCHAR(20) NOT NULL,
  Description TEXT NULL,
  Capacity INT NOT NULL,
  PricePerNight DECIMAL(10, 2) NOT NULL,
  Status ENUM('Available', 'Occupied', 'Maintenance', 'Unavailable') NOT NULL DEFAULT 'Available',
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (RoomID),
  UNIQUE KEY uq_room_number (RoomNumber),
  KEY idx_room_type (RoomTypeID),
  KEY idx_room_status (Status),
  CONSTRAINT fk_room_type FOREIGN KEY (RoomTypeID) REFERENCES RoomType (RoomTypeID),
  CONSTRAINT chk_room_capacity CHECK (Capacity > 0),
  CONSTRAINT chk_room_price CHECK (PricePerNight >= 0)
) ENGINE=InnoDB;

CREATE TABLE Facility (
  FacilityID INT NOT NULL AUTO_INCREMENT,
  FacilityName VARCHAR(100) NOT NULL,
  Description VARCHAR(255) NULL,
  PRIMARY KEY (FacilityID),
  UNIQUE KEY uq_facility_name (FacilityName)
) ENGINE=InnoDB;

CREATE TABLE RoomFacility (
  RoomID INT NOT NULL,
  FacilityID INT NOT NULL,
  PRIMARY KEY (RoomID, FacilityID),
  KEY idx_room_facility_facility (FacilityID),
  CONSTRAINT fk_room_facility_room FOREIGN KEY (RoomID) REFERENCES Room (RoomID) ON DELETE CASCADE,
  CONSTRAINT fk_room_facility_facility FOREIGN KEY (FacilityID) REFERENCES Facility (FacilityID) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE RoomImage (
  RoomImageID INT NOT NULL AUTO_INCREMENT,
  RoomID INT NOT NULL,
  ImagePath VARCHAR(500) NOT NULL,
  IsPrimary TINYINT(1) NOT NULL DEFAULT 0,
  SortOrder INT NOT NULL DEFAULT 0,
  PRIMARY KEY (RoomImageID),
  KEY idx_room_image_room (RoomID),
  UNIQUE KEY uq_room_primary_image ((IF(IsPrimary = 1, RoomID, NULL))),
  CONSTRAINT fk_room_image_room FOREIGN KEY (RoomID) REFERENCES Room (RoomID) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Room bookings
-- ---------------------------------------------------------------------------

CREATE TABLE Booking (
  BookingID INT NOT NULL AUTO_INCREMENT,
  CustomerID INT NOT NULL,
  RoomID INT NOT NULL,
  CheckInDate DATE NOT NULL,
  CheckOutDate DATE NOT NULL,
  GuestCount INT NOT NULL,
  BookingDate DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  TotalAmount DECIMAL(12, 2) NOT NULL,
  Status ENUM('Pending', 'Confirmed', 'Checked-in', 'Checked-out', 'Cancelled', 'No-show') NOT NULL DEFAULT 'Pending',
  SpecialRequests TEXT NULL,
  CreatedByUserID INT NULL COMMENT 'Staff user for walk-in or phone bookings. Null when the customer books online.',
  CancellationReason VARCHAR(255) NULL,
  CancelledAt DATETIME NULL,
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (BookingID),
  KEY idx_booking_customer (CustomerID),
  KEY idx_booking_room_dates (RoomID, CheckInDate, CheckOutDate, Status),
  KEY idx_booking_status (Status),
  CONSTRAINT fk_booking_customer FOREIGN KEY (CustomerID) REFERENCES Customer (CustomerID),
  CONSTRAINT fk_booking_room FOREIGN KEY (RoomID) REFERENCES Room (RoomID),
  CONSTRAINT fk_booking_created_by FOREIGN KEY (CreatedByUserID) REFERENCES UserAccount (UserID) ON DELETE SET NULL,
  CONSTRAINT chk_booking_dates CHECK (CheckOutDate > CheckInDate),
  CONSTRAINT chk_booking_guests CHECK (GuestCount > 0),
  CONSTRAINT chk_booking_amount CHECK (TotalAmount >= 0)
) ENGINE=InnoDB;

-- System table. Triggers insert and delete these rows. Do not edit them directly.
CREATE TABLE ConfirmedRoomStay (
  BookingID INT NOT NULL,
  RoomID INT NOT NULL,
  CheckInDate DATE NOT NULL,
  CheckOutDate DATE NOT NULL,
  PRIMARY KEY (BookingID),
  KEY idx_confirmed_stay_room (RoomID, CheckInDate, CheckOutDate),
  CONSTRAINT fk_stay_booking FOREIGN KEY (BookingID) REFERENCES Booking (BookingID) ON DELETE CASCADE,
  CONSTRAINT fk_stay_room FOREIGN KEY (RoomID) REFERENCES Room (RoomID),
  CONSTRAINT chk_stay_dates CHECK (CheckOutDate > CheckInDate)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Events and weddings
-- ---------------------------------------------------------------------------

CREATE TABLE EventVenue (
  EventVenueID INT NOT NULL AUTO_INCREMENT,
  VenueName VARCHAR(150) NOT NULL,
  Description TEXT NULL,
  Capacity INT NOT NULL,
  Location VARCHAR(150) NULL,
  BasePrice DECIMAL(12, 2) NOT NULL,
  Status ENUM('Available', 'Unavailable', 'Maintenance') NOT NULL DEFAULT 'Available',
  ImagePath VARCHAR(500) NULL,
  PRIMARY KEY (EventVenueID),
  UNIQUE KEY uq_venue_name (VenueName),
  CONSTRAINT chk_venue_capacity CHECK (Capacity > 0),
  CONSTRAINT chk_venue_price CHECK (BasePrice >= 0)
) ENGINE=InnoDB;

CREATE TABLE EventPackage (
  EventPackageID INT NOT NULL AUTO_INCREMENT,
  EventVenueID INT NULL COMMENT 'Null means the package can be used at any venue.',
  PackageName VARCHAR(150) NOT NULL,
  Description TEXT NULL,
  Price DECIMAL(12, 2) NOT NULL,
  IsActive TINYINT(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (EventPackageID),
  KEY idx_package_venue (EventVenueID),
  CONSTRAINT fk_package_venue FOREIGN KEY (EventVenueID) REFERENCES EventVenue (EventVenueID),
  CONSTRAINT chk_package_price CHECK (Price >= 0)
) ENGINE=InnoDB;

CREATE TABLE EventBooking (
  EventBookingID INT NOT NULL AUTO_INCREMENT,
  CustomerID INT NOT NULL,
  EventVenueID INT NOT NULL,
  EventPackageID INT NULL,
  EventType ENUM('Wedding', 'Banquet', 'Meeting', 'Other') NOT NULL,
  EventStart DATETIME NOT NULL,
  EventEnd DATETIME NOT NULL,
  GuestCount INT NOT NULL,
  RequestedServices TEXT NULL,
  EstimatedAmount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  Status ENUM('Pending', 'Approved', 'Confirmed', 'Completed', 'Cancelled', 'Rejected') NOT NULL DEFAULT 'Pending',
  Notes TEXT NULL,
  CancellationReason VARCHAR(255) NULL,
  CancelledAt DATETIME NULL,
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (EventBookingID),
  KEY idx_event_customer (CustomerID),
  KEY idx_event_venue_time (EventVenueID, EventStart, EventEnd, Status),
  KEY idx_event_package (EventPackageID),
  CONSTRAINT fk_event_customer FOREIGN KEY (CustomerID) REFERENCES Customer (CustomerID),
  CONSTRAINT fk_event_venue FOREIGN KEY (EventVenueID) REFERENCES EventVenue (EventVenueID),
  CONSTRAINT fk_event_package FOREIGN KEY (EventPackageID) REFERENCES EventPackage (EventPackageID),
  CONSTRAINT chk_event_time CHECK (EventEnd > EventStart),
  CONSTRAINT chk_event_guests CHECK (GuestCount > 0),
  CONSTRAINT chk_event_amount CHECK (EstimatedAmount >= 0)
) ENGINE=InnoDB;

-- System table for approved, confirmed, and completed event spans.
CREATE TABLE ConfirmedEventSlot (
  EventBookingID INT NOT NULL,
  EventVenueID INT NOT NULL,
  EventStart DATETIME NOT NULL,
  EventEnd DATETIME NOT NULL,
  PRIMARY KEY (EventBookingID),
  KEY idx_confirmed_event_venue (EventVenueID, EventStart, EventEnd),
  CONSTRAINT fk_slot_event FOREIGN KEY (EventBookingID) REFERENCES EventBooking (EventBookingID) ON DELETE CASCADE,
  CONSTRAINT fk_slot_venue FOREIGN KEY (EventVenueID) REFERENCES EventVenue (EventVenueID),
  CONSTRAINT chk_slot_time CHECK (EventEnd > EventStart)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Services, payments, invoices, notifications
-- ---------------------------------------------------------------------------

CREATE TABLE Service (
  ServiceID INT NOT NULL AUTO_INCREMENT,
  ServiceName VARCHAR(150) NOT NULL,
  Description TEXT NULL,
  Price DECIMAL(10, 2) NOT NULL,
  IsAvailable TINYINT(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (ServiceID),
  UNIQUE KEY uq_service_name (ServiceName),
  CONSTRAINT chk_service_price CHECK (Price >= 0)
) ENGINE=InnoDB;

CREATE TABLE ServiceRequest (
  ServiceRequestID INT NOT NULL AUTO_INCREMENT,
  BookingID INT NULL,
  EventBookingID INT NULL,
  ServiceID INT NOT NULL,
  Quantity INT NOT NULL DEFAULT 1,
  UnitPrice DECIMAL(10, 2) NOT NULL COMMENT 'Price copied at request time so later catalog changes do not rewrite history.',
  RequestNotes TEXT NULL,
  Status ENUM('Pending', 'In Progress', 'Completed', 'Cancelled') NOT NULL DEFAULT 'Pending',
  RequestedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UpdatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  LineTotal DECIMAL(12, 2) AS (Quantity * UnitPrice) STORED,
  PRIMARY KEY (ServiceRequestID),
  KEY idx_service_request_booking (BookingID),
  KEY idx_service_request_event (EventBookingID),
  KEY idx_service_request_service (ServiceID),
  CONSTRAINT fk_service_request_booking FOREIGN KEY (BookingID) REFERENCES Booking (BookingID),
  CONSTRAINT fk_service_request_event FOREIGN KEY (EventBookingID) REFERENCES EventBooking (EventBookingID),
  CONSTRAINT fk_service_request_service FOREIGN KEY (ServiceID) REFERENCES Service (ServiceID),
  CONSTRAINT chk_service_request_target CHECK (
    (BookingID IS NOT NULL AND EventBookingID IS NULL)
    OR (BookingID IS NULL AND EventBookingID IS NOT NULL)
  ),
  CONSTRAINT chk_service_request_qty CHECK (Quantity > 0),
  CONSTRAINT chk_service_request_price CHECK (UnitPrice >= 0)
) ENGINE=InnoDB;

CREATE TABLE Payment (
  PaymentID INT NOT NULL AUTO_INCREMENT,
  BookingID INT NULL,
  EventBookingID INT NULL,
  Amount DECIMAL(12, 2) NOT NULL,
  PaymentDate DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  Method ENUM('Cash', 'Card', 'Bank Transfer', 'Online') NOT NULL,
  ReferenceNumber VARCHAR(100) NULL,
  Status ENUM('Pending', 'Completed', 'Failed', 'Refunded') NOT NULL DEFAULT 'Pending',
  RecordedByUserID INT NULL,
  Notes VARCHAR(255) NULL,
  PRIMARY KEY (PaymentID),
  KEY idx_payment_booking (BookingID),
  KEY idx_payment_event (EventBookingID),
  KEY idx_payment_reference (ReferenceNumber),
  KEY idx_payment_date (PaymentDate),
  CONSTRAINT fk_payment_booking FOREIGN KEY (BookingID) REFERENCES Booking (BookingID),
  CONSTRAINT fk_payment_event FOREIGN KEY (EventBookingID) REFERENCES EventBooking (EventBookingID),
  CONSTRAINT fk_payment_recorded_by FOREIGN KEY (RecordedByUserID) REFERENCES UserAccount (UserID) ON DELETE SET NULL,
  CONSTRAINT chk_payment_target CHECK (
    (BookingID IS NOT NULL AND EventBookingID IS NULL)
    OR (BookingID IS NULL AND EventBookingID IS NOT NULL)
  ),
  CONSTRAINT chk_payment_amount CHECK (Amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE Invoice (
  InvoiceID INT NOT NULL AUTO_INCREMENT,
  InvoiceNumber VARCHAR(30) NOT NULL,
  BookingID INT NULL,
  EventBookingID INT NULL,
  IssueDate DATE NOT NULL,
  Subtotal DECIMAL(12, 2) NOT NULL,
  TaxAmount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  OtherCharges DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  Discount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  Total DECIMAL(12, 2) NOT NULL,
  Status ENUM('Issued', 'Paid', 'Void') NOT NULL DEFAULT 'Issued',
  PRIMARY KEY (InvoiceID),
  UNIQUE KEY uq_invoice_number (InvoiceNumber),
  UNIQUE KEY uq_invoice_booking (BookingID),
  UNIQUE KEY uq_invoice_event (EventBookingID),
  CONSTRAINT fk_invoice_booking FOREIGN KEY (BookingID) REFERENCES Booking (BookingID),
  CONSTRAINT fk_invoice_event FOREIGN KEY (EventBookingID) REFERENCES EventBooking (EventBookingID),
  CONSTRAINT chk_invoice_target CHECK (
    (BookingID IS NOT NULL AND EventBookingID IS NULL)
    OR (BookingID IS NULL AND EventBookingID IS NOT NULL)
  ),
  CONSTRAINT chk_invoice_subtotal CHECK (Subtotal >= 0),
  CONSTRAINT chk_invoice_tax CHECK (TaxAmount >= 0),
  CONSTRAINT chk_invoice_charges CHECK (OtherCharges >= 0),
  CONSTRAINT chk_invoice_discount CHECK (Discount >= 0),
  CONSTRAINT chk_invoice_total CHECK (Total >= 0 AND Total = Subtotal + TaxAmount + OtherCharges - Discount)
) ENGINE=InnoDB;

CREATE TABLE Notification (
  NotificationID INT NOT NULL AUTO_INCREMENT,
  UserID INT NOT NULL,
  Title VARCHAR(150) NOT NULL,
  Message TEXT NOT NULL,
  NotificationType ENUM(
    'BookingSubmitted',
    'BookingConfirmed',
    'BookingCancelled',
    'Payment',
    'StatusChange',
    'EventUpdate',
    'ServiceUpdate',
    'General'
  ) NOT NULL,
  IsRead TINYINT(1) NOT NULL DEFAULT 0,
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (NotificationID),
  KEY idx_notification_user (UserID, IsRead, CreatedAt),
  CONSTRAINT fk_notification_user FOREIGN KEY (UserID) REFERENCES UserAccount (UserID)
) ENGINE=InnoDB;

CREATE TABLE AuditLog (
  AuditLogID BIGINT NOT NULL AUTO_INCREMENT,
  UserID INT NULL,
  Action VARCHAR(50) NOT NULL,
  EntityName VARCHAR(80) NOT NULL,
  EntityID BIGINT NULL,
  Details TEXT NULL,
  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (AuditLogID),
  KEY idx_audit_user (UserID),
  KEY idx_audit_entity (EntityName, EntityID),
  CONSTRAINT fk_audit_user FOREIGN KEY (UserID) REFERENCES UserAccount (UserID) ON DELETE SET NULL
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------------
-- Triggers
-- ---------------------------------------------------------------------------

DELIMITER $$

CREATE TRIGGER trg_customer_before_insert
BEFORE INSERT ON Customer
FOR EACH ROW
BEGIN
  DECLARE v_role VARCHAR(50);

  SELECT r.RoleName INTO v_role
  FROM UserAccount ua
  INNER JOIN Role r ON r.RoleID = ua.RoleID
  WHERE ua.UserID = NEW.UserID;

  IF v_role IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Customer must be linked to a user account';
  END IF;

  IF v_role <> 'Customer' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Customer profile can only be linked to a Customer account';
  END IF;
END$$

CREATE TRIGGER trg_customer_before_update
BEFORE UPDATE ON Customer
FOR EACH ROW
BEGIN
  DECLARE v_role VARCHAR(50);

  SELECT r.RoleName INTO v_role
  FROM UserAccount ua
  INNER JOIN Role r ON r.RoleID = ua.RoleID
  WHERE ua.UserID = NEW.UserID;

  IF v_role IS NULL OR v_role <> 'Customer' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Customer profile can only be linked to a Customer account';
  END IF;
END$$

CREATE TRIGGER trg_user_before_update
BEFORE UPDATE ON UserAccount
FOR EACH ROW
BEGIN
  DECLARE v_role VARCHAR(50);
  DECLARE v_has_customer INT;

  IF NEW.RoleID <> OLD.RoleID THEN
    SELECT COUNT(*) INTO v_has_customer
    FROM Customer
    WHERE UserID = NEW.UserID;

    IF v_has_customer > 0 THEN
      SELECT RoleName INTO v_role FROM Role WHERE RoleID = NEW.RoleID;
      IF v_role <> 'Customer' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A customer profile cannot be moved to a staff role';
      END IF;
    END IF;
  END IF;
END$$

CREATE TRIGGER trg_booking_before_insert
BEFORE INSERT ON Booking
FOR EACH ROW
BEGIN
  DECLARE v_capacity INT;
  DECLARE v_room_status VARCHAR(20);
  DECLARE v_overlap INT;

  SELECT Capacity, Status INTO v_capacity, v_room_status
  FROM Room
  WHERE RoomID = NEW.RoomID
  FOR UPDATE;

  IF v_capacity IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room does not exist';
  END IF;

  IF NEW.GuestCount > v_capacity THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Guest count exceeds room capacity';
  END IF;

  IF NEW.Status IN ('Pending', 'Confirmed', 'Checked-in')
     AND v_room_status IN ('Maintenance', 'Unavailable') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room is not available for booking';
  END IF;

  IF NEW.Status IN ('Confirmed', 'Checked-in') THEN
    SELECT COUNT(*) INTO v_overlap
    FROM ConfirmedRoomStay
    WHERE RoomID = NEW.RoomID
      AND CheckInDate < NEW.CheckOutDate
      AND CheckOutDate > NEW.CheckInDate;

    IF v_overlap > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room has an overlapping confirmed booking';
    END IF;
  END IF;
END$$

CREATE TRIGGER trg_booking_after_insert
AFTER INSERT ON Booking
FOR EACH ROW
BEGIN
  IF NEW.Status IN ('Confirmed', 'Checked-in') THEN
    INSERT INTO ConfirmedRoomStay (BookingID, RoomID, CheckInDate, CheckOutDate)
    VALUES (NEW.BookingID, NEW.RoomID, NEW.CheckInDate, NEW.CheckOutDate);
  END IF;
END$$

CREATE TRIGGER trg_booking_before_update
BEFORE UPDATE ON Booking
FOR EACH ROW
BEGIN
  DECLARE v_capacity INT;
  DECLARE v_room_status VARCHAR(20);
  DECLARE v_overlap INT;

  SELECT Capacity, Status INTO v_capacity, v_room_status
  FROM Room
  WHERE RoomID = NEW.RoomID
  FOR UPDATE;

  IF v_capacity IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room does not exist';
  END IF;

  IF NEW.GuestCount > v_capacity THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Guest count exceeds room capacity';
  END IF;

  IF NEW.Status IN ('Pending', 'Confirmed', 'Checked-in')
     AND v_room_status IN ('Maintenance', 'Unavailable') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room is not available for booking';
  END IF;

  IF NEW.Status IN ('Confirmed', 'Checked-in') THEN
    SELECT COUNT(*) INTO v_overlap
    FROM ConfirmedRoomStay
    WHERE RoomID = NEW.RoomID
      AND BookingID <> NEW.BookingID
      AND CheckInDate < NEW.CheckOutDate
      AND CheckOutDate > NEW.CheckInDate;

    IF v_overlap > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Room has an overlapping confirmed booking';
    END IF;
  END IF;
END$$

CREATE TRIGGER trg_booking_after_update
AFTER UPDATE ON Booking
FOR EACH ROW
BEGIN
  DELETE FROM ConfirmedRoomStay WHERE BookingID = NEW.BookingID;

  IF NEW.Status IN ('Confirmed', 'Checked-in') THEN
    INSERT INTO ConfirmedRoomStay (BookingID, RoomID, CheckInDate, CheckOutDate)
    VALUES (NEW.BookingID, NEW.RoomID, NEW.CheckInDate, NEW.CheckOutDate);
  END IF;
END$$

CREATE TRIGGER trg_event_before_insert
BEFORE INSERT ON EventBooking
FOR EACH ROW
BEGIN
  DECLARE v_capacity INT;
  DECLARE v_venue_status VARCHAR(20);
  DECLARE v_package_venue INT;
  DECLARE v_overlap INT;

  SELECT Capacity, Status INTO v_capacity, v_venue_status
  FROM EventVenue
  WHERE EventVenueID = NEW.EventVenueID
  FOR UPDATE;

  IF v_capacity IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Event venue does not exist';
  END IF;

  IF NEW.GuestCount > v_capacity THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Guest count exceeds venue capacity';
  END IF;

  IF NEW.Status IN ('Pending', 'Approved', 'Confirmed')
     AND v_venue_status IN ('Maintenance', 'Unavailable') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Venue is not available for events';
  END IF;

  IF NEW.EventPackageID IS NOT NULL THEN
    SELECT EventVenueID INTO v_package_venue
    FROM EventPackage
    WHERE EventPackageID = NEW.EventPackageID;

    IF v_package_venue IS NOT NULL AND v_package_venue <> NEW.EventVenueID THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Package does not belong to the selected venue';
    END IF;
  END IF;

  IF NEW.Status IN ('Approved', 'Confirmed', 'Completed') THEN
    SELECT COUNT(*) INTO v_overlap
    FROM ConfirmedEventSlot
    WHERE EventVenueID = NEW.EventVenueID
      AND EventStart < NEW.EventEnd
      AND EventEnd > NEW.EventStart;

    IF v_overlap > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Venue has an overlapping confirmed event';
    END IF;
  END IF;
END$$

CREATE TRIGGER trg_event_after_insert
AFTER INSERT ON EventBooking
FOR EACH ROW
BEGIN
  IF NEW.Status IN ('Approved', 'Confirmed', 'Completed') THEN
    INSERT INTO ConfirmedEventSlot (EventBookingID, EventVenueID, EventStart, EventEnd)
    VALUES (NEW.EventBookingID, NEW.EventVenueID, NEW.EventStart, NEW.EventEnd);
  END IF;
END$$

CREATE TRIGGER trg_event_before_update
BEFORE UPDATE ON EventBooking
FOR EACH ROW
BEGIN
  DECLARE v_capacity INT;
  DECLARE v_venue_status VARCHAR(20);
  DECLARE v_package_venue INT;
  DECLARE v_overlap INT;

  SELECT Capacity, Status INTO v_capacity, v_venue_status
  FROM EventVenue
  WHERE EventVenueID = NEW.EventVenueID
  FOR UPDATE;

  IF v_capacity IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Event venue does not exist';
  END IF;

  IF NEW.GuestCount > v_capacity THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Guest count exceeds venue capacity';
  END IF;

  IF NEW.Status IN ('Pending', 'Approved', 'Confirmed')
     AND v_venue_status IN ('Maintenance', 'Unavailable') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Venue is not available for events';
  END IF;

  IF NEW.EventPackageID IS NOT NULL THEN
    SELECT EventVenueID INTO v_package_venue
    FROM EventPackage
    WHERE EventPackageID = NEW.EventPackageID;

    IF v_package_venue IS NOT NULL AND v_package_venue <> NEW.EventVenueID THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Package does not belong to the selected venue';
    END IF;
  END IF;

  IF NEW.Status IN ('Approved', 'Confirmed', 'Completed') THEN
    SELECT COUNT(*) INTO v_overlap
    FROM ConfirmedEventSlot
    WHERE EventVenueID = NEW.EventVenueID
      AND EventBookingID <> NEW.EventBookingID
      AND EventStart < NEW.EventEnd
      AND EventEnd > NEW.EventStart;

    IF v_overlap > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Venue has an overlapping confirmed event';
    END IF;
  END IF;
END$$

CREATE TRIGGER trg_event_after_update
AFTER UPDATE ON EventBooking
FOR EACH ROW
BEGIN
  DELETE FROM ConfirmedEventSlot WHERE EventBookingID = NEW.EventBookingID;

  IF NEW.Status IN ('Approved', 'Confirmed', 'Completed') THEN
    INSERT INTO ConfirmedEventSlot (EventBookingID, EventVenueID, EventStart, EventEnd)
    VALUES (NEW.EventBookingID, NEW.EventVenueID, NEW.EventStart, NEW.EventEnd);
  END IF;
END$$

CREATE PROCEDURE sp_search_available_rooms(
  IN p_check_in DATE,
  IN p_check_out DATE,
  IN p_guests INT,
  IN p_room_type_id INT,
  IN p_min_price DECIMAL(10, 2),
  IN p_max_price DECIMAL(10, 2)
)
READS SQL DATA
BEGIN
  IF p_check_in IS NULL OR p_check_out IS NULL OR p_check_out <= p_check_in THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Check-out date must be later than check-in date';
  END IF;

  IF p_guests IS NOT NULL AND p_guests < 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Guest count must be at least 1';
  END IF;

  SELECT
    r.RoomID,
    r.RoomNumber,
    r.RoomTypeID,
    rt.TypeName AS RoomType,
    r.Description,
    r.Capacity,
    r.PricePerNight,
    r.Status,
    DATEDIFF(p_check_out, p_check_in) AS Nights,
    r.PricePerNight * DATEDIFF(p_check_out, p_check_in) AS EstimatedRoomCost,
    GROUP_CONCAT(f.FacilityName ORDER BY f.FacilityName SEPARATOR ', ') AS Facilities
  FROM Room r
  INNER JOIN RoomType rt ON rt.RoomTypeID = r.RoomTypeID
  LEFT JOIN RoomFacility rf ON rf.RoomID = r.RoomID
  LEFT JOIN Facility f ON f.FacilityID = rf.FacilityID
  WHERE r.Status IN ('Available', 'Occupied')
    AND (p_guests IS NULL OR r.Capacity >= p_guests)
    AND (p_room_type_id IS NULL OR r.RoomTypeID = p_room_type_id)
    AND (p_min_price IS NULL OR r.PricePerNight >= p_min_price)
    AND (p_max_price IS NULL OR r.PricePerNight <= p_max_price)
    AND NOT EXISTS (
      SELECT 1
      FROM ConfirmedRoomStay s
      WHERE s.RoomID = r.RoomID
        AND s.CheckInDate < p_check_out
        AND s.CheckOutDate > p_check_in
    )
  GROUP BY
    r.RoomID,
    r.RoomNumber,
    r.RoomTypeID,
    rt.TypeName,
    r.Capacity,
    r.PricePerNight,
    r.Status,
    r.Description
  ORDER BY r.PricePerNight, r.RoomNumber;
END$$

DELIMITER ;

-- ---------------------------------------------------------------------------
-- Views
-- ---------------------------------------------------------------------------

CREATE VIEW vw_customer AS
SELECT
  c.CustomerID,
  c.UserID,
  ua.FullName,
  ua.Email,
  ua.Phone,
  c.Address,
  ua.Username,
  c.ImagePath,
  ua.AccountStatus
FROM Customer c
INNER JOIN UserAccount ua ON ua.UserID = c.UserID;

CREATE VIEW vw_room_catalogue AS
SELECT
  r.RoomID,
  r.RoomNumber,
  r.RoomTypeID,
  rt.TypeName AS RoomType,
  r.Description,
  r.Capacity,
  r.PricePerNight,
  r.Status,
  GROUP_CONCAT(f.FacilityName ORDER BY f.FacilityName SEPARATOR ', ') AS Facilities
FROM Room r
INNER JOIN RoomType rt ON rt.RoomTypeID = r.RoomTypeID
LEFT JOIN RoomFacility rf ON rf.RoomID = r.RoomID
LEFT JOIN Facility f ON f.FacilityID = rf.FacilityID
GROUP BY
  r.RoomID,
  r.RoomNumber,
  r.RoomTypeID,
  rt.TypeName,
  r.Capacity,
  r.PricePerNight,
  r.Status,
  r.Description;

CREATE VIEW vw_booking_balance AS
SELECT
  b.BookingID,
  b.CustomerID,
  b.RoomID,
  b.Status,
  b.TotalAmount,
  COALESCE(SUM(
    CASE
      WHEN p.Status = 'Completed' THEN p.Amount
      WHEN p.Status = 'Refunded' THEN -p.Amount
      ELSE 0
    END
  ), 0) AS AmountPaid,
  b.TotalAmount - COALESCE(SUM(
    CASE
      WHEN p.Status = 'Completed' THEN p.Amount
      WHEN p.Status = 'Refunded' THEN -p.Amount
      ELSE 0
    END
  ), 0) AS OutstandingBalance
FROM Booking b
LEFT JOIN Payment p ON p.BookingID = b.BookingID
GROUP BY b.BookingID, b.CustomerID, b.RoomID, b.Status, b.TotalAmount;

CREATE VIEW vw_event_balance AS
SELECT
  e.EventBookingID,
  e.CustomerID,
  e.EventVenueID,
  e.Status,
  e.EstimatedAmount,
  COALESCE(SUM(
    CASE
      WHEN p.Status = 'Completed' THEN p.Amount
      WHEN p.Status = 'Refunded' THEN -p.Amount
      ELSE 0
    END
  ), 0) AS AmountPaid,
  e.EstimatedAmount - COALESCE(SUM(
    CASE
      WHEN p.Status = 'Completed' THEN p.Amount
      WHEN p.Status = 'Refunded' THEN -p.Amount
      ELSE 0
    END
  ), 0) AS OutstandingBalance
FROM EventBooking e
LEFT JOIN Payment p ON p.EventBookingID = e.EventBookingID
GROUP BY e.EventBookingID, e.CustomerID, e.EventVenueID, e.Status, e.EstimatedAmount;

-- ---------------------------------------------------------------------------
-- Reference data
-- ---------------------------------------------------------------------------

INSERT INTO Role (RoleID, RoleName, Description) VALUES
  (1, 'Customer', 'Guest who searches, books, and manages their own reservations'),
  (2, 'Reception', 'Front-desk staff who manage walk-in bookings, check-in, and check-out'),
  (3, 'Event Coordinator', 'Staff who review and schedule wedding, banquet, and meeting requests'),
  (4, 'Finance', 'Staff who record payments, invoices, and outstanding balances'),
  (5, 'Manager', 'Staff who configure policy and view operational reports'),
  (6, 'Administrator', 'Staff who manage users, rooms, services, and system access');

INSERT INTO HotelPolicy (PolicyKey, PolicyValue, Description) VALUES
  ('currency_code', 'LKR', 'Currency used for room rates, event quotes, and payments'),
  ('tax_percent', '0', 'Tax percent applied when an invoice is generated'),
  ('cancellation_hours_before_checkin', '48', 'Minimum hours before check-in for a standard cancellation'),
  ('cancellation_refund_percent', '80', 'Refund percent applied inside the cancellation window'),
  ('require_payment_to_confirm', 'false', 'When true, a booking stays Pending until a payment is recorded'),
  ('max_advance_booking_days', '365', 'How far ahead a room can be reserved');

INSERT INTO RoomType (RoomTypeID, TypeName, Description, BasePrice, DefaultCapacity) VALUES
  (1, 'Standard Single', 'One guest, single bed', 8500.00, 1),
  (2, 'Standard Double', 'Couple or two guests, double bed', 12500.00, 2),
  (3, 'Deluxe', 'Larger room with seating area', 18500.00, 3),
  (4, 'Suite', 'Separate living space for longer stays', 32000.00, 4),
  (5, 'Family', 'Connected space for families', 24000.00, 5);

INSERT INTO Room (RoomID, RoomTypeID, RoomNumber, Description, Capacity, PricePerNight, Status) VALUES
  (1, 1, '101', 'Quiet single room on the first floor', 1, 8500.00, 'Available'),
  (2, 1, '102', 'Single room near the courtyard', 1, 8500.00, 'Available'),
  (3, 2, '201', 'Double room with garden outlook', 2, 12500.00, 'Available'),
  (4, 2, '202', 'Double room on the second floor', 2, 12500.00, 'Available'),
  (5, 2, '203', 'Double room with a work desk', 2, 13500.00, 'Available'),
  (6, 3, '301', 'Deluxe room with a seating area', 3, 18500.00, 'Available'),
  (7, 3, '302', 'Deluxe room with a sea view', 3, 19500.00, 'Available'),
  (8, 4, '401', 'Suite with a separate living room', 4, 32000.00, 'Available'),
  (9, 4, '402', 'Suite currently closed for maintenance', 4, 35000.00, 'Maintenance'),
  (10, 5, '501', 'Family room with space for five guests', 5, 24000.00, 'Available');

INSERT INTO Facility (FacilityID, FacilityName, Description) VALUES
  (1, 'Wi-Fi', 'Wireless internet in the room'),
  (2, 'Air Conditioning', 'In-room climate control'),
  (3, 'Television', 'Flat-screen television'),
  (4, 'Mini Bar', 'Stocked mini bar'),
  (5, 'Balcony', 'Private balcony'),
  (6, 'Sea View', 'Outlook toward the sea'),
  (7, 'Private Bathroom', 'En-suite bathroom');

INSERT INTO RoomFacility (RoomID, FacilityID) VALUES
  (1, 1), (1, 2), (1, 3), (1, 7),
  (2, 1), (2, 2), (2, 3), (2, 7),
  (3, 1), (3, 2), (3, 3), (3, 7),
  (4, 1), (4, 2), (4, 3), (4, 5), (4, 7),
  (5, 1), (5, 2), (5, 3), (5, 7),
  (6, 1), (6, 2), (6, 3), (6, 4), (6, 5), (6, 7),
  (7, 1), (7, 2), (7, 3), (7, 4), (7, 5), (7, 6), (7, 7),
  (8, 1), (8, 2), (8, 3), (8, 4), (8, 5), (8, 6), (8, 7),
  (9, 1), (9, 2), (9, 3), (9, 4), (9, 5), (9, 6), (9, 7),
  (10, 1), (10, 2), (10, 3), (10, 4), (10, 5), (10, 7);

INSERT INTO EventVenue (EventVenueID, VenueName, Description, Capacity, Location, BasePrice, Status) VALUES
  (1, 'Grand Ballroom', 'Main hall for weddings and banquets', 200, 'Ground floor', 150000.00, 'Available'),
  (2, 'Garden Pavilion', 'Outdoor pavilion for ceremonies', 120, 'Garden', 90000.00, 'Available'),
  (3, 'Meeting Room A', 'Boardroom for meetings', 20, 'Second floor', 15000.00, 'Available');

INSERT INTO EventPackage (EventPackageID, EventVenueID, PackageName, Description, Price, IsActive) VALUES
  (1, 1, 'Wedding Package', 'Hall, basic décor, and seating for a wedding', 250000.00, 1),
  (2, 1, 'Banquet Package', 'Dinner setup for a banquet in the ballroom', 180000.00, 1),
  (3, 2, 'Garden Ceremony', 'Outdoor ceremony setup', 120000.00, 1),
  (4, 3, 'Half-day Meeting', 'Half-day boardroom hire with seating', 25000.00, 1);

INSERT INTO Service (ServiceID, ServiceName, Description, Price, IsAvailable) VALUES
  (1, 'Airport Transfer', 'Pickup or drop-off at the airport', 3500.00, 1),
  (2, 'Extra Bed', 'Additional bed in the room', 2500.00, 1),
  (3, 'Laundry', 'Same-day laundry service', 1500.00, 1),
  (4, 'Spa Access', 'Access to the hotel spa', 5000.00, 1),
  (5, 'Floral Decoration', 'Floral arrangement for an event or room', 15000.00, 1),
  (6, 'Breakfast', 'Breakfast for one guest', 2000.00, 1);

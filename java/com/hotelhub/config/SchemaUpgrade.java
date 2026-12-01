package com.hotelhub.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SchemaUpgrade implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrade.class);
    private final JdbcTemplate jdbc;

    public SchemaUpgrade(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS ContactMessage (
                  MessageID INT NOT NULL AUTO_INCREMENT,
                  UserID INT NULL,
                  FullName VARCHAR(150) NOT NULL,
                  Email VARCHAR(150) NOT NULL,
                  Topic VARCHAR(80) NOT NULL,
                  Body TEXT NOT NULL,
                  Status ENUM('New', 'Read', 'Closed') NOT NULL DEFAULT 'New',
                  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (MessageID),
                  KEY idx_contact_status (Status),
                  KEY idx_contact_email (Email),
                  CONSTRAINT fk_contact_user FOREIGN KEY (UserID) REFERENCES UserAccount (UserID) ON DELETE SET NULL
                ) ENGINE=InnoDB
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS PasswordResetToken (
                  TokenID INT NOT NULL AUTO_INCREMENT,
                  UserID INT NOT NULL,
                  TokenHash CHAR(64) NOT NULL,
                  ExpiresAt DATETIME NOT NULL,
                  UsedAt DATETIME NULL,
                  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (TokenID),
                  UNIQUE KEY uq_reset_hash (TokenHash),
                  KEY idx_reset_user (UserID),
                  CONSTRAINT fk_reset_user FOREIGN KEY (UserID) REFERENCES UserAccount (UserID) ON DELETE CASCADE
                ) ENGINE=InnoDB
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS LoginAttempt (
                  AttemptID INT NOT NULL AUTO_INCREMENT,
                  IdentityKey VARCHAR(150) NOT NULL,
                  IpAddress VARCHAR(64) NULL,
                  Success TINYINT(1) NOT NULL,
                  CreatedAt DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  PRIMARY KEY (AttemptID),
                  KEY idx_login_identity (IdentityKey, CreatedAt)
                ) ENGINE=InnoDB
                """);
        addColumnIfMissing("Booking", "Version", "INT NOT NULL DEFAULT 0");
        addColumnIfMissing("EventBooking", "Version", "INT NOT NULL DEFAULT 0");
        log.info("HotelHUB data tables are ready.");
    }

    private void addColumnIfMissing(String table, String column, String definition) {
        Integer found = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
                """,
                Integer.class,
                table,
                column);
        if (found == null || found == 0) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }
}

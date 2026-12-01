package com.hotelhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "EventBooking")
@Getter
@Setter
@NoArgsConstructor
public class EventBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EventBookingID")
    private Long eventBookingId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CustomerID", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "EventVenueID", nullable = false)
    private EventVenue venue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "EventPackageID")
    private EventPackage eventPackage;

    @Column(name = "EventType", nullable = false, length = 20)
    private String eventType;

    @Column(name = "EventStart", nullable = false)
    private LocalDateTime eventStart;

    @Column(name = "EventEnd", nullable = false)
    private LocalDateTime eventEnd;

    @Column(name = "GuestCount", nullable = false)
    private Integer guestCount;

    @Column(name = "RequestedServices", columnDefinition = "TEXT")
    private String requestedServices;

    @Column(name = "EstimatedAmount", nullable = false, precision = 12, scale = 2)
    private BigDecimal estimatedAmount;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Column(name = "Notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "CancellationReason")
    private String cancellationReason;

    @Column(name = "CancelledAt")
    private LocalDateTime cancelledAt;

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "Version", nullable = false)
    private Integer version;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = "Pending";
        }
        if (estimatedAmount == null) {
            estimatedAmount = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}

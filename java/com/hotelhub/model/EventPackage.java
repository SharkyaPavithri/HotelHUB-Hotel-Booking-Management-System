package com.hotelhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "EventPackage")
@Getter
@Setter
@NoArgsConstructor
public class EventPackage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EventPackageID")
    private Long eventPackageId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "EventVenueID")
    private EventVenue venue;

    @Column(name = "PackageName", nullable = false, length = 150)
    private String packageName;

    @Column(name = "Description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "Price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "IsActive", nullable = false)
    private boolean active;
}

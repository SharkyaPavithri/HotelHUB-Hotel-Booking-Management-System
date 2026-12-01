package com.hotelhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "EventVenue")
@Getter
@Setter
@NoArgsConstructor
public class EventVenue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EventVenueID")
    private Long eventVenueId;

    @Column(name = "VenueName", nullable = false, length = 150)
    private String venueName;

    @Column(name = "Description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "Capacity", nullable = false)
    private Integer capacity;

    @Column(name = "Location", length = 150)
    private String location;

    @Column(name = "BasePrice", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice;

    @Column(name = "Status", nullable = false, length = 20)
    private String status;

    @Column(name = "ImagePath", length = 500)
    private String imagePath;
}

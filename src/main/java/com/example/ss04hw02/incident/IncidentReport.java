package com.example.ss04hw02.incident;

import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

@Entity
@Access(AccessType.FIELD)
@Table(
        name = "incident_reports",
        indexes = {
                @Index(name = "idx_incident_vehicle_plate", columnList = "vehicle_plate"),
                @Index(name = "idx_incident_occurred_at", columnList = "occurred_at")
        }
)
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Column(name = "driver_name", nullable = false, length = 100)
    private String driverName;

    @Column(name = "driver_phone", length = 20)
    private String driverPhone;

    @Column(name = "vehicle_plate", nullable = false, length = 20)
    private String vehiclePlate;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false, length = 30)
    private IncidentType incidentType;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "location", length = 255)
    private String location;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private IncidentSeverity severity;

    @Column(name = "ai_confidence", precision = 4, scale = 3)
    private BigDecimal aiConfidence;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Required by JPA/Hibernate. Application code should use {@link #create}. */
    protected IncidentReport() {
    }

    private IncidentReport(
            String driverName,
            String driverPhone,
            String vehiclePlate,
            IncidentType incidentType,
            String description,
            String location,
            Instant occurredAt,
            IncidentSeverity severity,
            BigDecimal aiConfidence
    ) {
        this.driverName = requireText(driverName, "driverName");
        this.driverPhone = driverPhone;
        this.vehiclePlate = requireText(vehiclePlate, "vehiclePlate");
        this.incidentType = Objects.requireNonNull(incidentType, "incidentType must not be null");
        this.description = requireText(description, "description");
        this.location = location;
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        this.severity = Objects.requireNonNull(severity, "severity must not be null");
        this.aiConfidence = aiConfidence;
    }

    public static IncidentReport create(
            String driverName,
            String driverPhone,
            String vehiclePlate,
            IncidentType incidentType,
            String description,
            String location,
            Instant occurredAt,
            IncidentSeverity severity,
            BigDecimal aiConfidence
    ) {
        return new IncidentReport(
                driverName,
                driverPhone,
                vehiclePlate,
                incidentType,
                description,
                location,
                occurredAt,
                severity,
                aiConfidence
        );
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    public Long getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getDriverName() {
        return driverName;
    }

    public String getDriverPhone() {
        return driverPhone;
    }

    public String getVehiclePlate() {
        return vehiclePlate;
    }

    public IncidentType getIncidentType() {
        return incidentType;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public IncidentSeverity getSeverity() {
        return severity;
    }

    public BigDecimal getAiConfidence() {
        return aiConfidence;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

package com.example.ss04hw02.incident;

/**
 * Immutable transport object containing exactly what the LLM extracted.
 *
 * <p>All values except confidence deliberately remain strings. AI output is an
 * untrusted boundary, so parsing and business validation belong to
 * {@link IncidentReportMapper}, not to persistence entities.</p>
 */
public record IncidentExtraction(
        String driverName,
        String driverPhone,
        String vehiclePlate,
        String incidentType,
        String description,
        String location,
        String occurredAt,
        String severity,
        Double confidence
) {
}

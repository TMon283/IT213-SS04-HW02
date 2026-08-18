package com.example.ss04hw02.incident;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class IncidentReportMapper {

    public IncidentReport toEntity(IncidentExtraction source) {
        if (source == null) {
            throw new IncidentValidationException(List.of("extraction must not be null"));
        }

        List<String> errors = new ArrayList<>();
        String driverName = requiredText(source.driverName(), "driverName", 100, errors);
        String driverPhone = optionalText(source.driverPhone(), "driverPhone", 20, errors);
        String vehiclePlate = requiredText(source.vehiclePlate(), "vehiclePlate", 20, errors);
        String description = requiredText(source.description(), "description", 2000, errors);
        String location = optionalText(source.location(), "location", 255, errors);
        IncidentType type = parseIncidentType(source.incidentType(), errors);
        IncidentSeverity severity = parseSeverity(source.severity(), errors);
        Instant occurredAt = parseInstant(source.occurredAt(), errors);
        BigDecimal confidence = parseConfidence(source.confidence(), errors);

        if (!errors.isEmpty()) {
            throw new IncidentValidationException(errors);
        }

        return IncidentReport.create(
                driverName,
                driverPhone,
                vehiclePlate.toUpperCase(Locale.ROOT),
                type,
                description,
                location,
                occurredAt,
                severity,
                confidence
        );
    }

    private static String requiredText(String value, String field, int maxLength, List<String> errors) {
        String normalized = optionalText(value, field, maxLength, errors);
        if (normalized == null) {
            errors.add(field + " is required");
        }
        return normalized;
    }

    private static String optionalText(String value, String field, int maxLength, List<String> errors) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() > maxLength) {
            errors.add(field + " exceeds " + maxLength + " characters");
        }
        return normalized;
    }

    private static IncidentType parseIncidentType(String value, List<String> errors) {
        String key = enumKey(value);
        if (key == null) {
            errors.add("incidentType is required");
            return null;
        }
        return switch (key) {
            case "COLLISION", "VA_CHAM", "TAI_NAN" -> IncidentType.COLLISION;
            case "BREAKDOWN", "HONG_XE", "SU_CO_XE" -> IncidentType.BREAKDOWN;
            case "TRAFFIC_VIOLATION", "VI_PHAM_GIAO_THONG" -> IncidentType.TRAFFIC_VIOLATION;
            case "CARGO_DAMAGE", "HU_HONG_HANG_HOA" -> IncidentType.CARGO_DAMAGE;
            case "OTHER", "KHAC" -> IncidentType.OTHER;
            default -> {
                errors.add("incidentType is unsupported: " + value);
                yield null;
            }
        };
    }

    private static IncidentSeverity parseSeverity(String value, List<String> errors) {
        String key = enumKey(value);
        if (key == null) {
            errors.add("severity is required");
            return null;
        }
        return switch (key) {
            case "LOW", "THAP", "NHE" -> IncidentSeverity.LOW;
            case "MEDIUM", "TRUNG_BINH" -> IncidentSeverity.MEDIUM;
            case "HIGH", "CAO", "NANG" -> IncidentSeverity.HIGH;
            case "CRITICAL", "NGHIEM_TRONG", "KHAN_CAP" -> IncidentSeverity.CRITICAL;
            default -> {
                errors.add("severity is unsupported: " + value);
                yield null;
            }
        };
    }

    private static String enumKey(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String noAccents = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return noAccents.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
    }

    private static Instant parseInstant(String value, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add("occurredAt is required");
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (DateTimeParseException ignored) {
            try {
                return OffsetDateTime.parse(value.trim()).toInstant();
            } catch (DateTimeParseException ex) {
                errors.add("occurredAt must be ISO-8601 and include a UTC offset: " + value);
                return null;
            }
        }
    }

    private static BigDecimal parseConfidence(Double value, List<String> errors) {
        if (value == null) {
            return null;
        }
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            errors.add("confidence must be between 0 and 1");
            return null;
        }
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }
}

package com.example.ss04hw02;

import com.example.ss04hw02.incident.IncidentExtraction;
import com.example.ss04hw02.incident.IncidentReport;
import com.example.ss04hw02.incident.IncidentReportMapper;
import com.example.ss04hw02.incident.IncidentValidationException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class Ss04Hw02ApplicationTests {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private IncidentReportMapper mapper;

    @Test
    @Transactional
    void recordAndEntityCanBeCreatedAndPersisted() throws NoSuchMethodException {
        String llmJson = """
                {
                  "driverName": "Nguyễn Văn An",
                  "driverPhone": null,
                  "vehiclePlate": "51c-123.45",
                  "incidentType": "Va chạm",
                  "description": "Xe va chạm nhẹ tại giao lộ",
                  "location": null,
                  "occurredAt": "2026-08-18T12:30:00+07:00",
                  "severity": "Trung bình",
                  "confidence": 0.92
                }
                """;
        BeanOutputConverter<IncidentExtraction> converter =
                new BeanOutputConverter<>(IncidentExtraction.class);
        IncidentExtraction extraction = converter.convert(llmJson);

        assertNotNull(extraction);
        IncidentReport report = mapper.toEntity(extraction);
        entityManager.persist(report);
        entityManager.flush();

        Constructor<IncidentReport> noArgConstructor = IncidentReport.class.getDeclaredConstructor();

        assertTrue(IncidentExtraction.class.isRecord());
        assertTrue(Modifier.isProtected(noArgConstructor.getModifiers()));
        assertNotNull(report.getId());
        assertNull(report.getDriverPhone());
        assertNull(report.getLocation());

        System.out.println("=== INCIDENT RUNTIME PROOF ===");
        System.out.println("BeanOutputConverter -> record = SUCCESS");
        System.out.println("DTO record instantiated: " + extraction);
        System.out.println("IncidentExtraction.isRecord = " + IncidentExtraction.class.isRecord());
        System.out.println("JPA no-arg constructor modifier = "
                + Modifier.toString(noArgConstructor.getModifiers()));
        System.out.println("Entity persisted; generated id = " + report.getId());
        System.out.println("Nullable fields accepted; driverPhone = " + report.getDriverPhone()
                + ", location = " + report.getLocation());
        System.out.println("Mapped enum/time/confidence = " + report.getIncidentType() + " / "
                + report.getOccurredAt() + " / " + report.getAiConfidence());
        System.out.println("=== END INCIDENT RUNTIME PROOF ===");
    }

    @Test
    void mapperRejectsUntrustedInvalidExtractionBeforePersistence() {
        IncidentExtraction invalid = new IncidentExtraction(
                " ", null, null, "không xác định", null, null,
                "18/08/2026 12:30", "rất gấp", 1.5
        );

        IncidentValidationException exception = assertThrows(
                IncidentValidationException.class,
                () -> mapper.toEntity(invalid)
        );

        assertTrue(exception.getErrors().size() >= 7);
        System.out.println("Defensive mapper rejected invalid LLM output before persistence: "
                + exception.getErrors());
    }
}

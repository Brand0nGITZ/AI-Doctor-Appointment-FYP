package com.careLink.backend.migration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AppointmentStatusMigrationTest {
    @Test
    void databaseConstraintAllowsEveryAppointmentLifecycleStatus() throws IOException {
        String migration;
        try (var stream = getClass().getResourceAsStream(
                "/db/migration/V25__allow_appointment_review_statuses.sql")) {
            assertTrue(stream != null, "The appointment status migration must exist.");
            migration = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String status : new String[] {
                "PENDING_REVIEW", "WAITING", "REJECTED", "IN_CONSULTATION", "COMPLETED", "CANCELLED"
        }) {
            assertTrue(migration.contains("'" + status + "'"),
                    () -> "Database constraint is missing appointment status " + status);
        }
    }
}

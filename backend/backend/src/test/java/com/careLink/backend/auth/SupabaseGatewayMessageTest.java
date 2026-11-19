package com.careLink.backend.auth;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SupabaseGatewayMessageTest {
    @Test
    void showsTheSignUpFunctionsMessageToThePatient() {
        String body = "{\"code\":\"PT409\",\"details\":null,\"hint\":null,\"message\":\"CareLink: This IC number was registered "
                + "at a clinic with a different phone number. Sign up with the phone number you gave the clinic, or ask the "
                + "clinic to update it first.\"}";
        assertEquals("This IC number was registered at a clinic with a different phone number. Sign up with the phone number "
                + "you gave the clinic, or ask the clinic to update it first.", SupabaseGateway.patientMessage(body));
    }

    @Test
    void otherDatabaseErrorsAreNotShown() {
        assertNull(SupabaseGateway.patientMessage("{\"code\":\"23505\",\"message\":\"duplicate key value violates unique constraint\"}"));
        assertNull(SupabaseGateway.patientMessage(null));
    }
}

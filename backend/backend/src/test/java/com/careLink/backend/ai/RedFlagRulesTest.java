package com.careLink.backend.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedFlagRulesTest {
    private final RedFlagRules rules = new RedFlagRules();

    @Test
    void detectsChestPain() {
        assertTrue(rules.matches("I have bad chest pain and my left arm feels numb"));
    }

    @Test
    void detectsBreathingDifficulty() {
        assertTrue(rules.matches("I can't breathe properly since noon"));
    }

    @Test
    void detectsStrokeSigns() {
        assertTrue(rules.matches("my face drooping suddenly and slurred speech"));
    }

    @Test
    void detectsSelfHarm() {
        assertTrue(rules.matches("I want to end my life"));
    }

    @Test
    void normalizesApostrophesAndCase() {
        assertTrue(rules.matches("I CAN’T BREATHE"));
        assertTrue(rules.matches("I CAN\u2019T BREATHE"));
    }

    @Test
    void ignoresRoutineSymptoms() {
        assertFalse(rules.matches("mild headache for two days"));
        assertFalse(rules.matches("slight sore throat and runny nose"));
    }

    @Test
    void ignoresExplicitlyDeniedEmergencySymptoms() {
        assertFalse(rules.matches("I have a cough but I don't have chest pain"));
        assertFalse(rules.matches("No chest pressure, only a mild fever"));
    }

    @Test
    void ignoresSelfHarmThatThePatientRulesOut() {
        assertFalse(rules.matches("sad all the time, can't sleep, no plan to hurt myself"));
        assertFalse(rules.matches("feeling low but not thinking of suicide"));
        assertTrue(rules.matches("I want to hurt myself"));
    }

    @Test
    void ignoresBenignUsesOfEmergencyWords() {
        assertFalse(rules.matches("mild headache on one side of my head for 2 days"));
        assertFalse(rules.matches("new shoes not fitting well, blister on heel"));
        assertFalse(rules.matches("almost choked on a fish bone yesterday, scratchy throat now"));
    }

    @Test
    void stillDetectsSpecificStrokeChokingAndSeizurePhrases() {
        assertTrue(rules.matches("sudden weakness on one side of my body"));
        assertTrue(rules.matches("my son is choking on a sweet"));
        assertTrue(rules.matches("my father is having a fit"));
    }

    @Test
    void ignoresEmptyInput() {
        assertFalse(rules.matches(""));
        assertFalse(rules.matches(null));
    }

    @Test
    void emergencyMessageAdvisesCalling999() {
        assertTrue(rules.emergencyMessage().contains("999"));
    }
}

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
    }

    @Test
    void ignoresRoutineSymptoms() {
        assertFalse(rules.matches("mild headache for two days"));
        assertFalse(rules.matches("slight sore throat and runny nose"));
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

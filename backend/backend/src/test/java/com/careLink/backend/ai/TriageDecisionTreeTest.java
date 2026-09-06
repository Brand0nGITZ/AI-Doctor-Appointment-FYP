package com.careLink.backend.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TriageDecisionTreeTest {
    private final TriageDecisionTree tree = new TriageDecisionTree();

    @Test
    void redFlagReportedOverridesToEmergency() {
        var extraction = new TriageExtraction("chest pain", "30 minutes", "SEVERE",
                "WORSENING", true, true, "healthy", true);
        assertEquals(TriageResult.EMERGENCY, tree.classify(extraction).urgency());
    }

    @Test
    void severeSymptomIsUrgent() {
        var extraction = new TriageExtraction("migraine", "2 days", "SEVERE",
                "UNCHANGED", true, false, "none", true);
        assertEquals(TriageResult.URGENT, tree.classify(extraction).urgency());
    }

    @Test
    void moderateWorseningIsUrgent() {
        var extraction = new TriageExtraction("cough", "3 days", "MODERATE",
                "WORSENING", true, false, "none", true);
        assertEquals(TriageResult.URGENT, tree.classify(extraction).urgency());
    }

    @Test
    void moderateWithHighRiskContextIsUrgent() {
        var extraction = new TriageExtraction("foot wound", "2 days", "MODERATE",
                "UNCHANGED", true, false, "diabetic", true);
        assertEquals(TriageResult.URGENT, tree.classify(extraction).urgency());
    }

    @Test
    void moderateStableLowRiskIsRoutine() {
        var extraction = new TriageExtraction("back ache", "3 days", "MODERATE",
                "UNCHANGED", true, false, "none", true);
        assertEquals(TriageResult.ROUTINE, tree.classify(extraction).urgency());
    }

    @Test
    void mildSymptomIsRoutine() {
        var extraction = new TriageExtraction("sore throat", "1 day", "MILD",
                "UNCHANGED", true, false, "none", true);
        assertEquals(TriageResult.ROUTINE, tree.classify(extraction).urgency());
    }

    @Test
    void summaryCombinesExtractedFields() {
        var extraction = new TriageExtraction("headache", "2 days", "MODERATE",
                "WORSENING", true, false, "none", true);
        String summary = tree.classify(extraction).symptomSummary();
        assertTrue(summary.contains("Headache"));
        assertTrue(summary.contains("2 days"));
        assertTrue(summary.contains("worsening"));
    }

    @Test
    void emergencyResultAdvises999() {
        var extraction = new TriageExtraction("chest pain", "30 minutes", "SEVERE",
                "WORSENING", true, true, "none", true);
        assertTrue(tree.classify(extraction).suggestedAction().contains("999"));
    }
}

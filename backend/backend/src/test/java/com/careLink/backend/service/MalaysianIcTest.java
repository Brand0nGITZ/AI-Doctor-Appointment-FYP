package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MalaysianIcTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 19);

    @Test
    void readsTheDateOfBirthFromTheFirstSixDigits() {
        assertEquals(Optional.of(LocalDate.of(1990, 3, 12)), MalaysianIc.dateOfBirth("900312-01-5678", TODAY));
        assertEquals(Optional.of(LocalDate.of(2015, 6, 12)), MalaysianIc.dateOfBirth("150612-14-1002", TODAY));
        assertEquals(Optional.of(LocalDate.of(2000, 2, 29)), MalaysianIc.dateOfBirth("000229-10-1234", TODAY));
    }

    @Test
    void refusesADateThatDoesNotExistOrIsInTheFuture() {
        assertTrue(MalaysianIc.dateOfBirth("991345-01-5678", TODAY).isEmpty());
        assertTrue(MalaysianIc.dateOfBirth("010229-01-5678", TODAY).isEmpty(), "2001 was not a leap year");
        assertTrue(MalaysianIc.dateOfBirth("261231-01-5678", TODAY).isEmpty(), "31 Dec 2026 has not happened yet");
        assertTrue(MalaysianIc.dateOfBirth("9003", TODAY).isEmpty());
    }

    @Test
    void theLastDigitIsOddForMenAndEvenForWomen() {
        assertEquals(Optional.of("MALE"), MalaysianIc.gender("900312-01-5677"));
        assertEquals(Optional.of("FEMALE"), MalaysianIc.gender("900312-01-5678"));
        assertTrue(MalaysianIc.gender("900312").isEmpty());
    }
}

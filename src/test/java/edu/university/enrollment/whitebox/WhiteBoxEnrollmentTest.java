package edu.university.enrollment.whitebox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WhiteBoxEnrollmentTest {

    // Short-circuit CFG: 1..9 decisions, 10..16 returns (see report).
    // P2: 1-2-11. The upper-bound age test alone cannot cover this path.
    @Test
    void cfg_Path9_AgeBelowMinimum() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("Y", 15, 0, false, false), 1));
        assertEquals(java.util.List.of("REJECTED:Y:AGE_OUT_OF_RANGE"), e.getAuditLog());
    }

    // P7: 1-2-3-4-5-6-7-8-15 (the right side of || is skipped).
    @Test
    void cfg_Path10_NegativeScholarship() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new ScholarshipParticipant("S", 25, 0, false, false, -1, false), 1));
        assertEquals(java.util.List.of("REJECTED:S:INVALID_SCHOLARSHIP"), e.getAuditLog());
    }

    // =========================================================================
    // Part 2-1: CFG & Edge-Pair Coverage for validateParticipant (TARGET: CFG)
    // =========================================================================

    @Test
    void cfg_Path1_EmptyId() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant(" ", 25, 0, false, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED::EMPTY_ID"));
    }

    @Test
    void cfg_Path2_AgeOutOfRange() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("P1", 105, 0, false, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED:P1:AGE_OUT_OF_RANGE"));
    }

    @Test
    void cfg_Path3_Blacklisted() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("P1", 25, 0, true, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED:P1:BLACKLISTED"));
    }

    @Test
    void cfg_Path4_InvalidHistory() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("P1", 25, -2, false, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED:P1:INVALID_HISTORY"));
    }

    @Test
    void cfg_Path5_PrerequisiteFailed() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, true);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("P1", 25, 0, false, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED:P1:PREREQUISITE"));
    }

    @Test
    void cfg_Path6_ValidRegularParticipant() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, true);
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant("P1", 25, 0, false, true), 1));
    }

    @Test
    void cfg_Path7_InvalidScholarshipPercent() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new ScholarshipParticipant("S1", 25, 0, false, false, 120, false), 1));
        assertTrue(e.getAuditLog().contains("REJECTED:S1:INVALID_SCHOLARSHIP"));
    }

    @Test
    void cfg_Path8_ValidScholarshipParticipant() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new ScholarshipParticipant("S1", 25, 0, false, false, 40, false), 1));
    }

    // =========================================================================
    // Part 2-2: CACC Coverage for calculatePayableAmount (TARGET: CACC)
    // Predicate: A(completed>0) && B(passedTest) && (C(age<=30) || D(Scholarship))
    // =========================================================================

    @Test
    void cacc_MajorClauseA_CompletedCourses() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        Participant pTrue = new Participant("P1", 25, 1, false, true);
        Participant pFalse = new Participant("P2", 25, 0, false, true);

        assertEquals(750, e.calculatePayableAmount(pTrue));
        assertEquals(950, e.calculatePayableAmount(pFalse));
    }

    @Test
    void cacc_MajorClauseB_PlacementTest() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        Participant pTrue = new Participant("P1", 25, 1, false, true);
        Participant pFalse = new Participant("P2", 25, 1, false, false);

        assertEquals(750, e.calculatePayableAmount(pTrue));
        assertEquals(850, e.calculatePayableAmount(pFalse));
    }

    @Test
    void cacc_MajorClauseC_AgeAtMost30() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        Participant pTrue = new Participant("P1", 30, 1, false, true);
        Participant pFalse = new Participant("P2", 31, 1, false, true);

        assertEquals(750, e.calculatePayableAmount(pTrue));
        assertEquals(850, e.calculatePayableAmount(pFalse));
    }

    @Test
    void cacc_MajorClauseD_ScholarshipInstance() {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        ScholarshipParticipant pTrue = new ScholarshipParticipant("S1", 35, 1, false, true, 20, false);
        Participant pFalse = new Participant("P2", 35, 1, false, true);

        assertEquals(700, e.calculatePayableAmount(pTrue));
        assertEquals(850, e.calculatePayableAmount(pFalse));
    }
}

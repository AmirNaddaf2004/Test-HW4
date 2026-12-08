package edu.university.enrollment.blackbox;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BlackBoxEnrollmentTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    void register_BlankId_Rejected(String blankId) {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        Participant p = new Participant(blankId, 20, 0, false, false);

        assertEquals(CourseEnrollment.RegistrationResult.REJECTED, enrollment.register(p, 10));
        assertEquals(CourseEnrollment.Status.REJECTED, enrollment.getStatus(""));
    }

    @ParameterizedTest
    @CsvSource({
            "15, REJECTED",
            "16, PAYMENT_REQUIRED",
            "17, PAYMENT_REQUIRED",
            "99, PAYMENT_REQUIRED",
            "100, PAYMENT_REQUIRED",
            "101, REJECTED"
    })
    void register_AgeBoundaries_ExpectedResult(int age, CourseEnrollment.RegistrationResult expected) {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        Participant p = new Participant("P1", age, 0, false, false);

        assertEquals(expected, enrollment.register(p, 10));
    }

    @ParameterizedTest
    @CsvSource({
            "-1, REJECTED",
            "0, PAYMENT_REQUIRED",
            "1, PAYMENT_REQUIRED"
    })
    void register_CompletedCoursesBoundaries(int completedCourses, CourseEnrollment.RegistrationResult expected) {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        Participant p = new Participant("P1", 25, completedCourses, false, false);

        assertEquals(expected, enrollment.register(p, 10));
    }

    @ParameterizedTest
    @CsvSource({
            "-1, REJECTED",
            "0, PAYMENT_REQUIRED",
            "1, PAYMENT_REQUIRED",
            "99, PAYMENT_REQUIRED",
            "100, PAYMENT_REQUIRED",
            "101, REJECTED"
    })
    void register_ScholarshipPercentBoundaries(int percent, CourseEnrollment.RegistrationResult expected) {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        ScholarshipParticipant sp = new ScholarshipParticipant("S1", 25, 0, false, false, percent, false);

        assertEquals(expected, enrollment.register(sp, 10));
    }

    @Test
    void pay_LockExpirationBoundaries() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 100);

        enrollment.pay("P1", false, 100);
        enrollment.pay("P1", false, 100);
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, enrollment.pay("P1", false, 100)); // lockedUntil = 115

        // B - 1 = 114 -> still locked
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, enrollment.pay("P1", true, 114));
        // B = 115 -> unlocked and paid
        assertEquals(CourseEnrollment.PaymentResult.PAID, enrollment.pay("P1", true, 115));
        assertEquals(CourseEnrollment.Status.ENROLLED, enrollment.getStatus("P1"));
    }

    @Test
    void fsm_IllegalTransitionsReturnExpectedResults() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        Participant p1 = new Participant("P1", 25, 0, false, false);
        Participant p2 = new Participant("P2", 25, 0, false, false);
        Participant p3 = new Participant("P3", 10, 0, false, false);

        // Unknown participant
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, enrollment.pay("UNKNOWN", true, 10));
        assertEquals(CourseEnrollment.CancelResult.NOT_CANCELLABLE, enrollment.cancel("UNKNOWN"));

        // Duplicate register
        enrollment.register(p1, 10);
        assertEquals(CourseEnrollment.RegistrationResult.ALREADY_PROCESSED, enrollment.register(p1, 11));

        // Pay on WAITLISTED, REJECTED, ENROLLED, CANCELLED
        enrollment.register(p2, 12); // WAITLISTED
        enrollment.register(p3, 13); // REJECTED
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, enrollment.pay("P2", true, 14));
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, enrollment.pay("P3", true, 14));
        assertEquals(CourseEnrollment.CancelResult.NOT_CANCELLABLE, enrollment.cancel("P3"));

        enrollment.pay("P1", true, 15); // ENROLLED
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, enrollment.pay("P1", true, 16));

        enrollment.cancel("P1"); // CANCELLED
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, enrollment.pay("P1", true, 17));
        assertEquals(CourseEnrollment.CancelResult.NOT_CANCELLABLE, enrollment.cancel("P1"));
    }

    @Test
    void fsm_CancelPendingPaymentAndCancelLocked() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 10);
        assertEquals(CourseEnrollment.CancelResult.CANCELLED, enrollment.cancel("P1"));
        assertEquals(CourseEnrollment.Status.CANCELLED, enrollment.getStatus("P1"));

        enrollment.register(new Participant("P2", 25, 0, false, false), 10);
        enrollment.pay("P2", false, 10);
        enrollment.pay("P2", false, 10);
        enrollment.pay("P2", false, 10); // LOCKED
        assertEquals(CourseEnrollment.CancelResult.NOT_CANCELLABLE, enrollment.cancel("P2"));
    }

    // --- 3 Critical Transition Pairs ---

    @Test
    void transitionPair_LockUnlockFailRelocksImmediately() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 100);

        enrollment.pay("P1", false, 100);
        enrollment.pay("P1", false, 100);
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, enrollment.pay("P1", false, 100)); // lockedUntil=115

        // Unlock at 115 but fail again -> failedAttempts becomes 4 (>=3), relocks until 130
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, enrollment.pay("P1", false, 115));
        assertEquals(CourseEnrollment.Status.LOCKED, enrollment.getStatus("P1"));
        assertEquals(130, enrollment.getLockedUntil("P1"));
        assertEquals(4, enrollment.getFailedAttempts("P1"));
    }

    @Test
    void transitionPair_CancelEnrolledPromotesWaitlistedWhoThenPays() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 100);
        enrollment.pay("P1", true, 101);
        enrollment.register(new Participant("P2", 25, 0, false, false), 102);

        assertEquals(CourseEnrollment.CancelResult.REFUNDED, enrollment.cancel("P1"));
        assertEquals(CourseEnrollment.Status.PENDING_PAYMENT, enrollment.getStatus("P2"));
        assertEquals(CourseEnrollment.PaymentResult.PAID, enrollment.pay("P2", true, 103));
        assertEquals(CourseEnrollment.Status.ENROLLED, enrollment.getStatus("P2"));
    }

    @Test
    void transitionPair_CancelFirstWaitlistedThenPromoteSecond() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 100);
        enrollment.pay("P1", true, 101);
        enrollment.register(new Participant("P2", 25, 0, false, false), 102);
        enrollment.register(new Participant("P3", 25, 0, false, false), 103);

        assertEquals(CourseEnrollment.CancelResult.CANCELLED, enrollment.cancel("P2"));
        assertEquals(CourseEnrollment.CancelResult.REFUNDED, enrollment.cancel("P1"));
        assertEquals(CourseEnrollment.Status.CANCELLED, enrollment.getStatus("P2"));
        assertEquals(CourseEnrollment.Status.PENDING_PAYMENT, enrollment.getStatus("P3"));
    }
}
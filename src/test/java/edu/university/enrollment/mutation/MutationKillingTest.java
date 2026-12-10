package edu.university.enrollment.mutation;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MutationKillingTest {

    @Test
    void waiverFalse_IsObservableAndDoesNotBypassAdvancedPrerequisite() {
        ScholarshipParticipant p = new ScholarshipParticipant("S", 25, 0, false, false, 20, false);
        assertFalse(p.hasPrerequisiteWaiver());
        assertFalse(p.satisfiesCoursePrerequisite(true));
        CourseEnrollment e = new CourseEnrollment(1, 1000, true);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED, e.register(p, 1));
        assertEquals(List.of("REJECTED:S:PREREQUISITE"), e.getAuditLog());
    }

    @Test
    void placementFalse_WithHistoryDoesNotEarnLoyaltyDiscount() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertEquals(850, e.calculatePayableAmount(new Participant("P", 25, 1, false, false)));
    }

    @Test
    void cancelledAndRejectedRecords_DoNotReserveCapacity() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED,
                e.register(new Participant("BAD", 15, 0, false, false), 1));
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant("P", 25, 0, false, false), 2));
        assertEquals(CourseEnrollment.CancelResult.CANCELLED, e.cancel("P"));
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant("NEXT", 25, 0, false, false), 3));
        assertEquals(List.of("REJECTED:BAD:AGE_OUT_OF_RANGE", "PAYMENT_REQUIRED:P:950:2",
                "CANCELLED:P", "PAYMENT_REQUIRED:NEXT:950:3"), e.getAuditLog());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = CourseEnrollment.Status.class,
            names = {"PENDING_PAYMENT", "ENROLLED", "LOCKED"})
    void eachActiveStatus_ReservesASeat(CourseEnrollment.Status status) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 1);
        if (status == CourseEnrollment.Status.ENROLLED) e.pay("P", true, 1);
        if (status == CourseEnrollment.Status.LOCKED)
            for (int i = 0; i < 3; i++) e.pay("P", false, 1);
        assertEquals(status, e.getStatus("P"));
        assertEquals(CourseEnrollment.RegistrationResult.WAITLISTED,
                e.register(new Participant("NEXT", 25, 0, false, false), 2));
        assertEquals(List.of("NEXT"), e.getWaitlistSnapshot());
    }

    @Test
    void refundWithEmptyWaitlist_DoesNotTryToRemoveAnElement() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 1);
        e.pay("P", true, 1);
        assertEquals(CourseEnrollment.CancelResult.REFUNDED, e.cancel("P"));
        assertEquals(List.of("PAYMENT_REQUIRED:P:950:1", "PAYMENT_ACCEPTED:P", "REFUNDED:P"), e.getAuditLog());
        assertTrue(e.getWaitlistSnapshot().isEmpty());
    }

    @Test
    void constructor_InvalidArguments_ThrowsExceptions() {
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(0, 1000, false));
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, -1, false));
        CourseEnrollment zeroPrice = new CourseEnrollment(1, 0, false);
        assertEquals(1, zeroPrice.getCapacity());
    }

    @Test
    void auditLog_RecordsAllLifecycleEventsAccurately() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        Participant p1 = new Participant(" P1 ", 25, 0, false, false);
        Participant p2 = new Participant("P2", 25, 0, false, false);

        enrollment.register(p1, 100);
        enrollment.register(p2, 101);
        enrollment.pay("P1", false, 102);
        enrollment.pay("P1", false, 103);
        enrollment.pay("P1", false, 104); // lockedUntil = 119
        enrollment.pay("P1", true, 119);   // unlocked + paid
        enrollment.cancel("P1");           // refunded + promotes P2

        List<String> log = enrollment.getAuditLog();
        assertEquals(List.of(
                "PAYMENT_REQUIRED:P1:950:100",
                "WAITLISTED:P2",
                "PAYMENT_FAILED:P1:1",
                "PAYMENT_FAILED:P1:2",
                "PAYMENT_FAILED:P1:3",
                "LOCKED:P1:119",
                "UNLOCKED:P1",
                "PAYMENT_ACCEPTED:P1",
                "REFUNDED:P1",
                "PROMOTED:P2"
        ), log);
        assertEquals(0, enrollment.getFailedAttempts("P1"));
        assertTrue(enrollment.getWaitlistSnapshot().isEmpty());
    }

    @Test
    void getters_UnknownParticipant_ReturnDefaultsOrThrow() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        assertNull(enrollment.getStatus("NONE"));
        assertEquals(0, enrollment.getFailedAttempts("NONE"));
        assertEquals(0, enrollment.getLockedUntil("NONE"));
        assertThrows(IllegalArgumentException.class, () -> enrollment.getPayableAmount("NONE"));
    }

    @Test
    void scholarshipParticipant_DiscountCapAt100AndWaiverAccessor() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, true);
        ScholarshipParticipant highScholarship =
                new ScholarshipParticipant("S1", 25, 1, false, true, 95, true);

        assertTrue(highScholarship.hasPrerequisiteWaiver());
        assertEquals(95, highScholarship.getMaximumDiscountPercent());
        assertEquals(0, enrollment.calculatePayableAmount(highScholarship));

        ScholarshipParticipant lowScholarship =
                new ScholarshipParticipant("S2", 25, 1, false, false, 10, false);
        assertEquals(15, lowScholarship.getMaximumDiscountPercent());
        assertFalse(lowScholarship.satisfiesCoursePrerequisite(true));
    }

    @Test
    void waitlistSnapshot_ReflectsActiveWaitlistAndRemovals() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 10);
        enrollment.register(new Participant("P2", 25, 0, false, false), 11);
        enrollment.register(new Participant("P3", 25, 0, false, false), 12);

        assertEquals(List.of("P2", "P3"), enrollment.getWaitlistSnapshot());
        enrollment.cancel("P2");
        assertEquals(List.of("P3"), enrollment.getWaitlistSnapshot());
    }
}

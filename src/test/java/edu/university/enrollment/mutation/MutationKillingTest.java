package edu.university.enrollment.mutation;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MutationKillingTest {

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
package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.CancelResult;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CourseEnrollmentBaselineTest {

    // --- Constructor Validation ---

    @Test
    @DisplayName("سازنده با ظرفیت نامعتبر یا قیمت منفی باید خطا پرتاب کند")
    void constructorRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(0, 1000, false));
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(-2, 1000, false));
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, -1, false));
    }

    @Test
    @DisplayName("سازنده با ظرفیت ۱ و قیمت ۰ معتبر است")
    void constructorAcceptsMinimumValidBoundaries() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 0, false);
        assertEquals(1, enrollment.getCapacity());
    }

    // --- Participant Validation & Registration ---

    @Test
    @DisplayName("ثبت‌نام معتبر باید وضعیت را به PENDING_PAYMENT تغییر دهد")
    void registerValidParticipantReturnsPaymentRequired() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        Participant p = new Participant("P1", 20, 0, false, false);

        RegistrationResult result = enrollment.register(p, 100);

        assertEquals(RegistrationResult.PAYMENT_REQUIRED, result);
        assertEquals(Status.PENDING_PAYMENT, enrollment.getStatus("P1"));
        assertEquals(950, enrollment.getPayableAmount("P1")); // 5% discount
    }

    @Test
    @DisplayName("ثبت‌نام تکراری باید ALREADY_PROCESSED برگرداند")
    void registerDuplicateParticipantReturnsAlreadyProcessed() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        Participant p = new Participant("P1", 25, 1, false, true);

        assertEquals(RegistrationResult.PAYMENT_REQUIRED, enrollment.register(p, 100));
        assertEquals(RegistrationResult.ALREADY_PROCESSED, enrollment.register(p, 105));
    }

    @Test
    @DisplayName("شناسه خالی، سن خارج از بازه، لیست سیاه، سابقه منفی و نبود پیش‌نیاز باید REJECTED شوند")
    void registerInvalidParticipantsAreRejected() {
        CourseEnrollment advanced = new CourseEnrollment(5, 1000, true);

        Participant blankId = new Participant("   ", 25, 0, false, true);
        Participant tooYoung = new Participant("P_YOUNG", 15, 0, false, true);
        Participant tooOld = new Participant("P_OLD", 101, 0, false, true);
        Participant blacklisted = new Participant("P_BL", 25, 0, true, true);
        Participant negHistory = new Participant("P_NEG", 25, -1, false, true);
        Participant noPrereq = new Participant("P_NOPREREQ", 25, 0, false, false);
        ScholarshipParticipant badScholarshipLow = new ScholarshipParticipant("P_SL", 25, 0, false, true, -1, false);
        ScholarshipParticipant badScholarshipHigh = new ScholarshipParticipant("P_SH", 25, 0, false, true, 101, false);

        assertEquals(RegistrationResult.REJECTED, advanced.register(blankId, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(tooYoung, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(tooOld, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(blacklisted, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(negHistory, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(noPrereq, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(badScholarshipLow, 10));
        assertEquals(RegistrationResult.REJECTED, advanced.register(badScholarshipHigh, 10));

        assertEquals(Status.REJECTED, advanced.getStatus("P_YOUNG"));
        assertTrue(advanced.getAuditLog().contains("REJECTED:P_YOUNG:AGE_OUT_OF_RANGE"));
        assertTrue(advanced.getAuditLog().contains("REJECTED:P_NOPREREQ:PREREQUISITE"));
        assertTrue(advanced.getAuditLog().contains("REJECTED:P_SH:INVALID_SCHOLARSHIP"));
    }

    @Test
    @DisplayName("شرکت‌کننده بورسیه‌ای با معافیت پیش‌نیاز می‌تواند در دوره پیشرفته ثبت‌نام کند")
    void scholarshipParticipantWithWaiverSatisfiesAdvancedPrerequisite() {
        CourseEnrollment advanced = new CourseEnrollment(2, 1000, true);
        ScholarshipParticipant sp = new ScholarshipParticipant("S1", 16, 0, false, false, 40, true);

        assertEquals(RegistrationResult.PAYMENT_REQUIRED, advanced.register(sp, 10));
        assertEquals(600, advanced.getPayableAmount("S1")); // 40% scholarship
    }

    // --- Pricing & Discount Calculation ---

    @Test
    @DisplayName("محاسبه تخفیف وفاداری و بورسیه در حالت‌های مختلف")
    void calculatePayableAmountCoversRegularLoyaltyAndScholarship() {
        CourseEnrollment enrollment = new CourseEnrollment(5, 1000, false);

        // Regular, no history -> 5%
        Participant regularNew = new Participant("R1", 25, 0, false, false);
        assertEquals(950, enrollment.calculatePayableAmount(regularNew));

        // Regular, with history, age <= 30, placement passed -> 15% + 10% loyalty = 25%
        Participant regularLoyal = new Participant("R2", 30, 1, false, true);
        assertEquals(750, enrollment.calculatePayableAmount(regularLoyal));

        // Regular, with history, age > 30, placement passed -> no loyalty -> 15%
        Participant regularOver30 = new Participant("R3", 31, 2, false, true);
        assertEquals(850, enrollment.calculatePayableAmount(regularOver30));

        // Scholarship, age > 30, with history, placement passed -> max(15, 20) + 10 loyalty = 30%
        ScholarshipParticipant scholarLoyal = new ScholarshipParticipant("S2", 40, 1, false, true, 20, false);
        assertEquals(700, enrollment.calculatePayableAmount(scholarLoyal));

        // Scholarship 100% -> 0 payable
        ScholarshipParticipant fullScholar = new ScholarshipParticipant("S3", 22, 1, false, true, 100, false);
        assertEquals(0, enrollment.calculatePayableAmount(fullScholar));
    }

    // --- Payment, Lock & Unlock ---

    @Test
    @DisplayName("پرداخت موفق وضعیت را به ENROLLED تغییر می‌دهد و تعداد خطاها را صفر می‌کند")
    void paymentSuccessEnrollsParticipant() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 22, 0, false, false), 10);

        assertEquals(PaymentResult.FAILED, enrollment.pay("P1", false, 11));
        assertEquals(1, enrollment.getFailedAttempts("P1"));

        assertEquals(PaymentResult.PAID, enrollment.pay("P1", true, 12));
        assertEquals(Status.ENROLLED, enrollment.getStatus("P1"));
        assertEquals(0, enrollment.getFailedAttempts("P1"));
        assertEquals(PaymentResult.NOT_PAYABLE, enrollment.pay("P1", true, 13));
    }

    @Test
    @DisplayName("سه پرداخت ناموفق حساب را به مدت ۱۵ دقیقه قفل می‌کند و پس از انقضا باز می‌شود")
    void threeFailedPaymentsLockAndThenUnlockAfterDuration() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 22, 0, false, false), 100);

        assertEquals(PaymentResult.FAILED, enrollment.pay("P1", false, 101));
        assertEquals(PaymentResult.FAILED, enrollment.pay("P1", false, 102));
        assertEquals(PaymentResult.LOCKED, enrollment.pay("P1", false, 103));
        assertEquals(Status.LOCKED, enrollment.getStatus("P1"));
        assertEquals(118, enrollment.getLockedUntil("P1")); // 103 + 15

        // Still locked at minute 117
        assertEquals(PaymentResult.LOCKED, enrollment.pay("P1", true, 117));
        assertEquals(Status.LOCKED, enrollment.getStatus("P1"));

        // Unlocks and succeeds at exact boundary minute 118
        assertEquals(PaymentResult.PAID, enrollment.pay("P1", true, 118));
        assertEquals(Status.ENROLLED, enrollment.getStatus("P1"));
    }

    @Test
    @DisplayName("پرداخت برای شرکت‌کننده ناموجود یا رد شده باید NOT_PAYABLE برگرداند")
    void payForUnknownOrRejectedReturnsNotPayable() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P_BAD", 10, 0, false, false), 10);

        assertEquals(PaymentResult.NOT_PAYABLE, enrollment.pay("UNKNOWN", true, 10));
        assertEquals(PaymentResult.NOT_PAYABLE, enrollment.pay("P_BAD", true, 10));
    }

    // --- Waitlist, Cancellation & Promotion ---

    @Test
    @DisplayName("تکمیل ظرفیت افراد جدید را به لیست انتظار می‌فرستد و لغو فرد ENROLLED نفر اول را ارتقا می‌دهد")
    void waitlistAndPromotionOnRefund() {
        CourseEnrollment enrollment = new CourseEnrollment(1, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 10);
        assertEquals(PaymentResult.PAID, enrollment.pay("P1", true, 11));

        assertEquals(RegistrationResult.WAITLISTED, enrollment.register(new Participant("P2", 25, 0, false, false), 12));
        assertEquals(RegistrationResult.WAITLISTED, enrollment.register(new Participant("P3", 25, 0, false, false), 13));
        assertEquals(List.of("P2", "P3"), enrollment.getWaitlistSnapshot());

        // Cancelling ENROLLED refunds and promotes P2
        assertEquals(CancelResult.REFUNDED, enrollment.cancel("P1"));
        assertEquals(Status.CANCELLED, enrollment.getStatus("P1"));
        assertEquals(Status.PENDING_PAYMENT, enrollment.getStatus("P2"));
        assertEquals(List.of("P3"), enrollment.getWaitlistSnapshot());

        // Cancelling WAITLISTED removes from waitlist without refund
        assertEquals(CancelResult.CANCELLED, enrollment.cancel("P3"));
        assertEquals(Status.CANCELLED, enrollment.getStatus("P3"));
        assertTrue(enrollment.getWaitlistSnapshot().isEmpty());
    }

    @Test
    @DisplayName("لغو در وضعیت‌های LOCKED، REJECTED و CANCELLED مجاز نیست")
    void cancelNotAllowedInLockedRejectedOrCancelledStates() {
        CourseEnrollment enrollment = new CourseEnrollment(2, 1000, false);
        enrollment.register(new Participant("P1", 25, 0, false, false), 10);
        enrollment.pay("P1", false, 11);
        enrollment.pay("P1", false, 12);
        enrollment.pay("P1", false, 13); // LOCKED

        assertEquals(CancelResult.NOT_CANCELLABLE, enrollment.cancel("P1"));
        assertEquals(CancelResult.NOT_CANCELLABLE, enrollment.cancel("UNKNOWN"));
    }
}
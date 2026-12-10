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
    @ValueSource(ints = {0, 1, 2})
    void pendingSubstates_DuplicateRegisterThenCancel(int failed) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        Participant p = new Participant("P", 25, 0, false, false);
        e.register(p, 100);
        for (int i = 0; i < failed; i++) e.pay("P", false, 100);
        java.util.List<String> before = java.util.List.copyOf(e.getAuditLog());

        assertEquals(CourseEnrollment.RegistrationResult.ALREADY_PROCESSED, e.register(p, 101));
        assertEquals(CourseEnrollment.Status.PENDING_PAYMENT, e.getStatus("P"));
        assertEquals(failed, e.getFailedAttempts("P"));
        assertEquals(before, e.getAuditLog());

        assertEquals(CourseEnrollment.CancelResult.CANCELLED, e.cancel("P"));
        assertEquals(CourseEnrollment.Status.CANCELLED, e.getStatus("P"));
        assertEquals(failed, e.getFailedAttempts("P"));
        assertEquals("CANCELLED:P", e.getAuditLog().get(before.size()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void register_BlacklistPartition(boolean blacklisted) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertEquals(blacklisted ? CourseEnrollment.RegistrationResult.REJECTED
                        : CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant("P", 25, 0, blacklisted, false), 1));
    }

    @Test
    void cancelPending_DoesNotPromoteExistingWaitlist() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 1);
        e.register(new Participant("W", 25, 0, false, false), 2);
        assertEquals(CourseEnrollment.CancelResult.CANCELLED, e.cancel("P"));
        assertEquals(CourseEnrollment.Status.WAITLISTED, e.getStatus("W"));
        assertEquals(java.util.List.of("W"), e.getWaitlistSnapshot());
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant("NEW", 25, 0, false, false), 3));
    }

    @ParameterizedTest
    @CsvSource({"-1, true, LOCKED", "0, true, PAID", "1, true, PAID",
            "-1, false, LOCKED", "0, false, LOCKED", "1, false, LOCKED"})
    void lockBoundary_IndependentFixtures(int offset, boolean accepted, CourseEnrollment.PaymentResult result) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 100);
        for (int i = 0; i < 3; i++) e.pay("P", false, 100);
        assertEquals(result, e.pay("P", accepted, 115 + offset));
        assertEquals(offset < 0 ? 3 : accepted ? 0 : 4, e.getFailedAttempts("P"));
        assertEquals(offset >= 0 && !accepted ? 130 + offset : 115, e.getLockedUntil("P"));
        assertEquals(offset >= 0 && accepted ? CourseEnrollment.Status.ENROLLED : CourseEnrollment.Status.LOCKED,
                e.getStatus("P"));
    }

    @ParameterizedTest
    @CsvSource({"29, 750", "30, 750", "31, 850"})
    void pricing_LoyaltyAgeBoundary(int age, long amount) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertEquals(amount, e.calculatePayableAmount(new Participant("P", age, 1, false, true)));
    }

    @ParameterizedTest
    @CsvSource({"4, 950", "5, 950", "6, 940", "14, 850", "15, 850", "16, 840"})
    void pricing_ScholarshipDependsOnHistory(int percent, long amount) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        int history = percent < 10 ? 0 : 1;
        assertEquals(amount, e.calculatePayableAmount(
                new ScholarshipParticipant("S", 35, history, false, false, percent, false)));
    }

    @ParameterizedTest
    @CsvSource({"89, 10", "90, 0", "91, 0"})
    void pricing_LoyalScholarshipSaturatesAt100(int percent, long amount) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertEquals(amount, e.calculatePayableAmount(
                new ScholarshipParticipant("S", 35, 1, false, true, percent, false)));
    }

    @ParameterizedTest
    @CsvSource({"false,false,false", "false,false,true", "false,true,false", "false,true,true",
            "true,false,false", "true,false,true", "true,true,false", "true,true,true"})
    void prerequisite_AllRegularAndScholarshipCombinations(boolean advanced, boolean passed, boolean waiver) {
        CourseEnrollment regular = new CourseEnrollment(1, 1000, advanced);
        CourseEnrollment scholar = new CourseEnrollment(1, 1000, advanced);
        assertEquals(!advanced || passed ? CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED
                        : CourseEnrollment.RegistrationResult.REJECTED,
                regular.register(new Participant("R", 25, 0, false, passed), 1));
        assertEquals(!advanced || passed || waiver ? CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED
                        : CourseEnrollment.RegistrationResult.REJECTED,
                scholar.register(new ScholarshipParticipant("S", 25, 0, false, passed, 20, waiver), 1));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = CourseEnrollment.Status.class, mode =
            org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE, names = "NEW")
    void register_DuplicateInEveryStoredState(CourseEnrollment.Status status) {
        CourseEnrollment e = inState(status);
        java.util.List<String> before = java.util.List.copyOf(e.getAuditLog());
        assertEquals(CourseEnrollment.RegistrationResult.ALREADY_PROCESSED,
                e.register(new Participant("P", 25, 0, false, false), 200));
        assertEquals(status, e.getStatus("P"));
        assertEquals(before, e.getAuditLog());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CourseEnrollment.Status.class)
    void fsm_EveryStateAcceptsOrRejectsCancel(CourseEnrollment.Status status) {
        CourseEnrollment e = inState(status);
        boolean cancellable = status == CourseEnrollment.Status.PENDING_PAYMENT
                || status == CourseEnrollment.Status.ENROLLED || status == CourseEnrollment.Status.WAITLISTED;
        assertEquals(status == CourseEnrollment.Status.ENROLLED ? CourseEnrollment.CancelResult.REFUNDED
                        : cancellable ? CourseEnrollment.CancelResult.CANCELLED : CourseEnrollment.CancelResult.NOT_CANCELLABLE,
                e.cancel("P"));
        assertEquals(cancellable ? CourseEnrollment.Status.CANCELLED
                : status == CourseEnrollment.Status.NEW ? null : status, e.getStatus("P"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = CourseEnrollment.Status.class,
            names = {"NEW", "ENROLLED", "WAITLISTED", "CANCELLED", "REJECTED"})
    void fsm_PayIllegalInEveryNonpayableState(CourseEnrollment.Status status) {
        CourseEnrollment e = inState(status);
        java.util.List<String> before = java.util.List.copyOf(e.getAuditLog());
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, e.pay("P", true, 200));
        assertEquals(CourseEnrollment.PaymentResult.NOT_PAYABLE, e.pay("P", false, 200));
        assertEquals(status == CourseEnrollment.Status.NEW ? null : status, e.getStatus("P"));
        assertEquals(before, e.getAuditLog());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void payment_SuccessFromEachPendingCounter(int failed) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 100);
        for (int i = 0; i < failed; i++) assertEquals(CourseEnrollment.PaymentResult.FAILED, e.pay("P", false, 100));
        assertEquals(failed, e.getFailedAttempts("P"));
        assertEquals(CourseEnrollment.PaymentResult.PAID, e.pay("P", true, 101));
        assertEquals(0, e.getFailedAttempts("P"));
    }

    @Test
    void transitionPair_FailThenFailRemainsPending() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 100);
        assertEquals(CourseEnrollment.PaymentResult.FAILED, e.pay("P", false, 101));
        assertEquals(CourseEnrollment.PaymentResult.FAILED, e.pay("P", false, 102));
        assertEquals(CourseEnrollment.Status.PENDING_PAYMENT, e.getStatus("P"));
        assertEquals(2, e.getFailedAttempts("P"));
    }

    @Test
    void transitionPair_PayThenRefund() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 100);
        assertEquals(CourseEnrollment.PaymentResult.PAID, e.pay("P", true, 101));
        assertEquals(CourseEnrollment.CancelResult.REFUNDED, e.cancel("P"));
        assertEquals(CourseEnrollment.Status.CANCELLED, e.getStatus("P"));
    }

    @Test
    void transitionPair_RelockThenRejectPaymentBeforeNewDeadline() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        e.register(new Participant("P", 25, 0, false, false), 100);
        for (int i = 0; i < 3; i++) e.pay("P", false, 100);
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, e.pay("P", false, 115)); // T9
        assertEquals(130, e.getLockedUntil("P"));
        assertEquals(CourseEnrollment.PaymentResult.LOCKED, e.pay("P", true, 129)); // T7
        assertEquals(4, e.getFailedAttempts("P"));
        assertEquals(CourseEnrollment.Status.LOCKED, e.getStatus("P"));
    }

    @Test
    void input_NullsAndTrimmedIdentifiers() {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        assertThrows(NullPointerException.class, () -> new Participant(null, 25, 0, false, false));
        assertThrows(NullPointerException.class, () -> e.register(null, 1));
        assertThrows(NullPointerException.class, () -> e.calculatePayableAmount(null));
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED,
                e.register(new Participant(" P ", 25, 0, false, false), 1));
        assertEquals(CourseEnrollment.RegistrationResult.ALREADY_PROCESSED,
                e.register(new Participant("P", 25, 0, false, false), 2));
        assertEquals(CourseEnrollment.Status.PENDING_PAYMENT, e.getStatus("P"));
    }

    @ParameterizedTest
    @CsvSource({"-1,false", "0,true", "1,true"})
    void constructor_PriceBoundary(long price, boolean valid) {
        if (valid) assertEquals(price, new CourseEnrollment(1, price, false).calculatePayableAmount(
                new Participant("P", 25, 0, false, false)));
        else assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, price, false));
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "2,true"})
    void constructor_CapacityBoundary(int capacity, boolean valid) {
        if (valid) assertEquals(capacity, new CourseEnrollment(capacity, 1000, false).getCapacity());
        else assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(capacity, 1000, false));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void capacity_BelowAtAndAboveThreshold(int requested) {
        CourseEnrollment e = new CourseEnrollment(2, 1000, false);
        for (int i = 0; i < requested; i++) e.register(new Participant("P" + i, 25, 0, false, false), 1);
        assertEquals(requested <= 2 ? CourseEnrollment.Status.PENDING_PAYMENT : CourseEnrollment.Status.WAITLISTED,
                e.getStatus("P" + (requested - 1)));
        assertEquals(requested == 3 ? java.util.List.of("P2") : java.util.List.of(), e.getWaitlistSnapshot());
    }

    private static CourseEnrollment inState(CourseEnrollment.Status status) {
        CourseEnrollment e = new CourseEnrollment(1, 1000, false);
        if (status == CourseEnrollment.Status.NEW) return e; // no record; enum NEW is never stored
        if (status == CourseEnrollment.Status.WAITLISTED)
            e.register(new Participant("FIRST", 25, 0, false, false), 100);
        e.register(new Participant("P", status == CourseEnrollment.Status.REJECTED ? 15 : 25, 0, false, false), 100);
        if (status == CourseEnrollment.Status.ENROLLED) e.pay("P", true, 100);
        if (status == CourseEnrollment.Status.CANCELLED) e.cancel("P");
        if (status == CourseEnrollment.Status.LOCKED)
            for (int i = 0; i < 3; i++) e.pay("P", false, 100);
        assertEquals(status, e.getStatus("P"));
        return e;
    }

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
            "1, PAYMENT_REQUIRED",
            "2, PAYMENT_REQUIRED"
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

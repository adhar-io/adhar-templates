{%- if values.inServiceBatch %}
package io.adhar.service.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;

import io.quarkus.test.junit.QuarkusTest;

/**
 * The in-service batch job against a real PostgreSQL (Dev Services) with the
 * Flyway-migrated Quartz job store: the scheduler is clustered and holds both
 * triggers, a run settles the valid payments of its business day only, and the
 * same identity again is a no-op.
 */
@QuarkusTest
class SettlementJobTest {

    @Inject
    SettlementJob job;

    @Inject
    BusinessCalendar calendar;

    @Inject
    Scheduler quartz;

    @Inject
    DataSource dataSource;

    @Test
    void theScheduleIsOneClusteredQuartzStoreWithBothTriggers() throws SchedulerException {
        assertTrue(quartz.getMetaData().isJobStoreClustered(), "every replica must share one schedule");
        assertTrue(quartz.getMetaData().isJobStoreSupportsPersistence(), "the job store is the database");
        Set<String> triggers = quartz.getTriggerKeys(GroupMatcher.anyTriggerGroup()).stream()
                .map(TriggerKey::getName).collect(Collectors.toSet());
        assertTrue(triggers.containsAll(Set.of("settlement-close", "settlement-intraday")), "triggers: " + triggers);
    }

    @Test
    void aRunSettlesItsDaysValidPaymentsOnce() throws SQLException {
        LocalDate day = LocalDate.of(2026, 11, 3);
        payment(1001, day, " acc-1 ", "10.005");
        payment(1002, day, "acc-2", "20");
        payment(1003, day, "", "5");          // no account: rejected
        payment(1004, day, "acc-4", "-1");    // not positive: rejected
        payment(1005, day.plusDays(1), "acc-5", "7"); // another day: untouched

        SettlementJob.Run run = job.settle(day, "close");
        assertEquals(2, run.settled());
        assertEquals(2, run.rejected());
        assertEquals("ACC-1 10.01", settlement(1001));
        assertEquals("ACC-2 20.00", settlement(1002));
        assertEquals(0, count("SELECT count(*) FROM public.settlements WHERE payment_id IN (1003, 1004, 1005)"));

        // The same identity again does nothing; another cycle is a run of its own.
        payment(1006, day, "acc-6", "1");
        assertEquals(run, job.settle(day, "close"));
        assertEquals(0, count("SELECT count(*) FROM public.settlements WHERE payment_id = 1006"));
        assertEquals(3, job.settle(day, "intraday").settled());
    }

    @Test
    void theCalendarSkipsWeekendsAndHolidays() {
        assertTrue(calendar.isBusinessDay(LocalDate.of(2026, 11, 3)));   // a Tuesday
        assertFalse(calendar.isBusinessDay(LocalDate.of(2026, 11, 7)));  // a Saturday
        assertFalse(calendar.isBusinessDay(LocalDate.of(2026, 11, 8)));  // a Sunday
    }

    private void payment(long id, LocalDate day, String account, String amount) throws SQLException {
        try (var db = dataSource.getConnection();
             var st = db.prepareStatement("INSERT INTO public.payments (id, business_date, account, amount) VALUES (?, ?, ?, ?)")) {
            st.setLong(1, id);
            st.setObject(2, day);
            st.setString(3, account);
            st.setBigDecimal(4, new BigDecimal(amount));
            st.executeUpdate();
        }
    }

    private String settlement(long paymentId) throws SQLException {
        try (var db = dataSource.getConnection();
             var st = db.prepareStatement("SELECT account || ' ' || amount FROM public.settlements WHERE payment_id = ?")) {
            st.setLong(1, paymentId);
            try (var rs = st.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private int count(String sql) throws SQLException {
        try (var db = dataSource.getConnection(); var st = db.createStatement(); var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
{%- endif %}

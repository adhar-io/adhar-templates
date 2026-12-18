{%- if values.inServiceBatch %}
package io.adhar.service.batch;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

import javax.sql.DataSource;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.jboss.logging.Logger;

import io.quarkus.quartz.Nonconcurrent;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.ScheduledExecution;

/**
 * The sample in-service batch job: settles a business day's payments, copying
 * each valid row of {@code public.payments} into {@code public.settlements}.
 *
 * <p>It runs inside this service on Quarkus's Quartz scheduler with a CLUSTERED
 * JDBC job store in the service's own PostgreSQL (schema {@code batch},
 * application.properties): every replica shares one schedule, so a slot fires
 * on one replica only, and a replica that dies mid-run has its fire recovered
 * by another ({@code requests-recovery}). {@link Nonconcurrent} keeps two runs
 * of a trigger from overlapping anywhere in the cluster.
 *
 * <p>Two triggers, on the {@link BusinessCalendar}:
 * <ul>
 *   <li>{@code close} — 18:00 on business days;</li>
 *   <li>{@code intraday} — every 15 minutes from 09:00 to 17:00 on business days.</li>
 * </ul>
 * A run's identity is its business date (the slot's date, never now()) and its
 * cycle. An identity that COMPLETED is skipped when it fires again, so
 * {@code intraday} keeps trying every 15 minutes until the day's settlement
 * succeeds and then does nothing. A run is one transaction: the settlements and
 * the run's record commit together or not at all, so a failed or interrupted
 * run leaves nothing half-written, and the next fire starts it again.
 *
 * <p>A job that is long, heavy, partitioned, or that operators must run, stop
 * and restart belongs in a platform {@code BatchJob} (a batch template) instead:
 * an in-service run shares this pod with the request traffic, and a rollout
 * stops it.
 */
@ApplicationScoped
public class SettlementJob {

    private static final Logger LOG = Logger.getLogger(SettlementJob.class);

    @Inject
    DataSource dataSource;

    @Inject
    BusinessCalendar calendar;

    @Scheduled(identity = "settlement-close", cron = "{batch.settlement.close.cron}",
            timeZone = "{batch.time-zone}", skipExecutionIf = BusinessCalendar.class)
    @Nonconcurrent
    void close(ScheduledExecution execution) throws SQLException {
        settle(calendar.businessDate(execution), "close");
    }

    @Scheduled(identity = "settlement-intraday", cron = "{batch.settlement.intraday.cron}",
            timeZone = "{batch.time-zone}", skipExecutionIf = BusinessCalendar.class)
    @Nonconcurrent
    void intraday(ScheduledExecution execution) throws SQLException {
        settle(calendar.businessDate(execution), "intraday");
    }

    /**
     * Settles {@code businessDate} for {@code cycle}, once.
     *
     * @return what the run did, or what the run that completed this identity did
     */
    @Transactional
    public Run settle(LocalDate businessDate, String cycle) throws SQLException {
        try (Connection db = dataSource.getConnection()) {
            Run done = completed(db, businessDate, cycle);
            if (done != null) {
                LOG.debugf("settlement %s/%s already completed; skipped", businessDate, cycle);
                return done;
            }
            int settled = update(db, """
                    INSERT INTO public.settlements (payment_id, business_date, account, amount)
                    SELECT id, business_date, upper(trim(account)), round(amount, 2)
                      FROM public.payments
                     WHERE business_date = ? AND coalesce(trim(account), '') <> '' AND amount > 0
                    ON CONFLICT (payment_id) DO UPDATE
                       SET business_date = excluded.business_date,
                           account = excluded.account,
                           amount = excluded.amount
                    """, businessDate);
            int rejected = count(db, """
                    SELECT count(*) FROM public.payments
                     WHERE business_date = ? AND (coalesce(trim(account), '') = '' OR amount IS NULL OR amount <= 0)
                    """, businessDate);
            try (PreparedStatement st = db.prepareStatement("""
                    INSERT INTO public.settlement_runs (business_date, cycle, status, settled, rejected, finished_at)
                    VALUES (?, ?, 'COMPLETED', ?, ?, now())
                    """)) {
                st.setDate(1, Date.valueOf(businessDate));
                st.setString(2, cycle);
                st.setInt(3, settled);
                st.setInt(4, rejected);
                st.executeUpdate();
            }
            if (rejected > 0) {
                LOG.warnf("settlement %s/%s: %d payment(s) rejected (no account, or an amount that is not positive)",
                        businessDate, cycle, rejected);
            }
            LOG.infof("settlement %s/%s completed: %d settled, %d rejected", businessDate, cycle, settled, rejected);
            return new Run(businessDate, cycle, settled, rejected);
        }
    }

    private static Run completed(Connection db, LocalDate businessDate, String cycle) throws SQLException {
        try (PreparedStatement st = db.prepareStatement("""
                SELECT settled, rejected FROM public.settlement_runs
                 WHERE business_date = ? AND cycle = ? AND status = 'COMPLETED'
                """)) {
            st.setDate(1, Date.valueOf(businessDate));
            st.setString(2, cycle);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? new Run(businessDate, cycle, rs.getInt(1), rs.getInt(2)) : null;
            }
        }
    }

    private static int update(Connection db, String sql, LocalDate businessDate) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setDate(1, Date.valueOf(businessDate));
            return st.executeUpdate();
        }
    }

    private static int count(Connection db, String sql, LocalDate businessDate) throws SQLException {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setDate(1, Date.valueOf(businessDate));
            try (ResultSet rs = st.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** One settlement run: its identity and what it did. */
    public record Run(LocalDate businessDate, String cycle, int settled, int rejected) {
    }
}
{%- endif %}

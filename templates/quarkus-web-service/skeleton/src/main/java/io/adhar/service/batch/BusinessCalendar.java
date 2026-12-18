{%- if values.inServiceBatch %}
package io.adhar.service.batch;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.ScheduledExecution;

/**
 * The business calendar the settlement triggers run on: Saturdays and Sundays
 * are not business days, nor are the holidays in {@code batch.calendar.holidays};
 * a date listed in {@code batch.calendar.business-days} is one even on a weekend.
 * A fire on any other day is skipped ({@code skipExecutionIf} on the job), and
 * the scheduler's Dev UI and metrics count it as skipped.
 *
 * <p>Days are read in {@code batch.time-zone}, the zone of the triggers.
 */
@Singleton
public class BusinessCalendar implements Scheduled.SkipPredicate {

    private final ZoneId zone;
    private final Set<DayOfWeek> weekend;
    private final Set<LocalDate> holidays;
    private final Set<LocalDate> businessDays;

    BusinessCalendar(@ConfigProperty(name = "batch.time-zone") ZoneId zone,
                     @ConfigProperty(name = "batch.calendar.weekend-days") List<DayOfWeek> weekend,
                     @ConfigProperty(name = "batch.calendar.holidays") Optional<List<LocalDate>> holidays,
                     @ConfigProperty(name = "batch.calendar.business-days") Optional<List<LocalDate>> businessDays) {
        this.zone = zone;
        this.weekend = Set.copyOf(weekend);
        this.holidays = Set.copyOf(holidays.orElse(List.of()));
        this.businessDays = Set.copyOf(businessDays.orElse(List.of()));
    }

    /** True to skip: the slot's day, in the triggers' zone, is not a business day. */
    @Override
    public boolean test(ScheduledExecution execution) {
        return !isBusinessDay(businessDate(execution));
    }

    /** The business date of a fire: its SCHEDULED time's date in the triggers' zone, never now(). */
    public LocalDate businessDate(ScheduledExecution execution) {
        return execution.getScheduledFireTime().atZone(zone).toLocalDate();
    }

    public boolean isBusinessDay(LocalDate day) {
        if (businessDays.contains(day)) {
            return true;
        }
        return !weekend.contains(day.getDayOfWeek()) && !holidays.contains(day);
    }
}
{%- endif %}

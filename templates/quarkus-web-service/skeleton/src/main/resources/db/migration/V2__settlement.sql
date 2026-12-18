{%- if values.inServiceBatch %}
-- The sample settlement job's tables (io.adhar.service.batch.SettlementJob).
-- Replace them with the service's own as it grows: add V3__…, never edit a
-- migration that has run.

-- What the service has received: one row per payment.
CREATE TABLE IF NOT EXISTS public.payments (
    id            BIGINT PRIMARY KEY,
    business_date DATE   NOT NULL,
    account       TEXT,
    amount        NUMERIC(18, 2)
);
CREATE INDEX IF NOT EXISTS payments_business_date ON public.payments (business_date, id);

-- What the job writes: one row per settled payment, upserted on its key.
CREATE TABLE IF NOT EXISTS public.settlements (
    payment_id    BIGINT PRIMARY KEY,
    business_date DATE           NOT NULL,
    account       TEXT           NOT NULL,
    amount        NUMERIC(18, 2) NOT NULL
);

-- One row per completed run: its identity (the business date and the cycle)
-- is what makes a later fire of the same identity a no-op.
CREATE TABLE IF NOT EXISTS public.settlement_runs (
    business_date DATE        NOT NULL,
    cycle         TEXT        NOT NULL,
    status        TEXT        NOT NULL,
    settled       INTEGER     NOT NULL,
    rejected      INTEGER     NOT NULL,
    finished_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (business_date, cycle)
);
{%- endif %}

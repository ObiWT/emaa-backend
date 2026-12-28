-- =========================
-- V4: One martial art catalog shared by all schools, English-only data
-- =========================

-- 1. What each school offers and for how much
CREATE TABLE school_martial_art (
    school_id       INT NOT NULL REFERENCES school(id) ON DELETE CASCADE,
    martial_art_id  INT NOT NULL REFERENCES martial_art(id) ON DELETE CASCADE,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    credit_payment  INT,
    monthly_payment INT,
    yearly_payment  INT,
    PRIMARY KEY (school_id, martial_art_id)
);

CREATE INDEX idx_school_martial_art_martial_art ON school_martial_art(martial_art_id);

-- 2. Merge the per-school copies: the lowest id of each code becomes the catalog row
CREATE TEMPORARY TABLE martial_art_merge ON COMMIT DROP AS
SELECT id AS old_id, MIN(id) OVER (PARTITION BY code) AS new_id
FROM martial_art;

INSERT INTO school_martial_art (school_id, martial_art_id, active, credit_payment, monthly_payment, yearly_payment)
SELECT ma.school_id, m.new_id, COALESCE(ma.active, TRUE), ma.credit_payment, ma.monthly_payment, ma.yearly_payment
FROM martial_art ma
JOIN martial_art_merge m ON m.old_id = ma.id
WHERE ma.school_id IS NOT NULL;

UPDATE training t SET martial_art_id = m.new_id
FROM martial_art_merge m WHERE t.martial_art_id = m.old_id AND m.old_id <> m.new_id;

UPDATE student_martial_art s SET martial_art_id = m.new_id
FROM martial_art_merge m WHERE s.martial_art_id = m.old_id AND m.old_id <> m.new_id;

UPDATE credit_transaction c SET martial_art_id = m.new_id
FROM martial_art_merge m WHERE c.martial_art_id = m.old_id AND m.old_id <> m.new_id;

DELETE FROM martial_art ma
USING martial_art_merge m WHERE ma.id = m.old_id AND m.old_id <> m.new_id;

-- 3. The catalog keeps only shared attributes (also drops UNIQUE (code, school_id))
ALTER TABLE martial_art
    DROP COLUMN school_id,
    DROP COLUMN active,
    DROP COLUMN credit_payment,
    DROP COLUMN monthly_payment,
    DROP COLUMN yearly_payment,
    ADD CONSTRAINT martial_art_code_key UNIQUE (code);

UPDATE martial_art SET name = 'Wing Tsun Kids' WHERE code = 'WING_TSUN_KIDS';

-- 4. English column name
ALTER TABLE student RENAME COLUMN mobil TO mobile;

-- 5. Codes and real period columns instead of free-text descriptions
ALTER TABLE credit_transaction
    ADD COLUMN transaction_type VARCHAR(20),
    ADD COLUMN period_month INT,
    ADD COLUMN period_year INT;

UPDATE credit_transaction SET transaction_type = CASE
    WHEN payment_type IN ('MONTHLY', 'YEARLY') THEN 'PAYMENT'
    WHEN description = 'DOBITIE KREDITU'       THEN 'TOP_UP'
    WHEN description LIKE 'Vr%'                THEN 'REFUND'
    WHEN description LIKE 'Odpo%'              THEN 'DEDUCTION'
    WHEN amount < 0                            THEN 'DEDUCTION'
    ELSE 'TOP_UP'
END;

UPDATE credit_transaction
SET period_month = split_part(description, '/', 1)::INT,
    period_year  = split_part(description, '/', 2)::INT
WHERE payment_type = 'MONTHLY' AND description ~ '^\d{1,2}/\d{4}$';

UPDATE credit_transaction
SET period_year = description::INT
WHERE payment_type = 'YEARLY' AND description ~ '^\d{4}$';

-- Fails on purpose if an old payment has no readable period
ALTER TABLE credit_transaction
    ALTER COLUMN transaction_type SET NOT NULL,
    ADD CONSTRAINT credit_transaction_type_check
        CHECK (transaction_type IN ('PAYMENT', 'TOP_UP', 'DEDUCTION', 'REFUND')),
    ADD CONSTRAINT credit_transaction_period_check CHECK (
        CASE payment_type
            WHEN 'MONTHLY' THEN period_year IS NOT NULL AND period_month IS NOT NULL AND period_month BETWEEN 1 AND 12
            WHEN 'YEARLY'  THEN period_year IS NOT NULL AND period_month IS NULL
            ELSE period_year IS NULL AND period_month IS NULL
        END
    ),
    DROP COLUMN description;

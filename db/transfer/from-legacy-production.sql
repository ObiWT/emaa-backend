-- One-off transfer of the old production data (branch "production") to the new data model.
-- Expects the old tables in schema "legacy" and a freshly migrated, empty schema "public"
-- with the martial art catalog from db/seed/emaa.sql. All old data belongs to Wing Tsun.
-- Runs in one transaction: any failed check rolls everything back.
\set ON_ERROR_STOP on
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.school) OR EXISTS (SELECT 1 FROM public.student) THEN
        RAISE EXCEPTION 'Target database is not empty';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.martial_art WHERE code = 'WING_TSUN') THEN
        RAISE EXCEPTION 'Run db/seed/emaa.sql first';
    END IF;
END $$;

-- Trainings entered twice for the same school and day: keep the newest one
CREATE TEMPORARY TABLE training_map ON COMMIT DROP AS
SELECT id AS old_id, max(id) OVER (PARTITION BY school_id, date) AS new_id
FROM legacy.training;

INSERT INTO public.school (id, name, address)
SELECT id, name, address FROM legacy.school;

INSERT INTO public.school_martial_art (school_id, martial_art_id, active, credit_payment, monthly_payment, yearly_payment)
SELECT s.id, ma.id, TRUE, s.credit_payment, s.monthly_payment, s.yearly_payment
FROM legacy.school s
JOIN public.martial_art ma ON ma.code = 'WING_TSUN';

INSERT INTO public.user_account (id, username, password, school_id, active)
SELECT id, username, password, school_id, TRUE FROM legacy.user_account;

INSERT INTO public.user_role (user_id, role_id)
SELECT u.id, r.id
FROM legacy.user_account u
JOIN public.role r ON r.code = 'APP_INSTRUCTOR';

INSERT INTO public.student (id, firstname, lastname, gender, id_card, street, street_no, city, zip_code, mobile, email,
                            school_id, vegetarian, gluten_free, active, birthdate, created_at, national_id, student_type)
SELECT id, firstname, lastname, gender, id_card, street, street_no, city, zip_code, mobil, email,
       school_id, vegetarian, gluten_free, active, birthdate, created_at, national_id, student_type
FROM legacy.student;

INSERT INTO public.student_martial_art (student_id, martial_art_id, active, grade, base_payment_amount, payment_type, credit)
SELECT s.id, ma.id, TRUE, s.grade, s.base_payment_amount, s.payment_type, COALESCE(s.credit, 0)
FROM legacy.student s
JOIN public.martial_art ma ON ma.code = 'WING_TSUN';

INSERT INTO public.training (id, date, school_id, martial_art_id)
SELECT t.id, t.date, t.school_id, ma.id
FROM legacy.training t
JOIN training_map m ON m.old_id = t.id AND m.new_id = t.id
JOIN public.martial_art ma ON ma.code = 'WING_TSUN';

-- A student present in any of the merged trainings stays present
INSERT INTO public.attendance (id, student_id, training_id, present)
SELECT max(a.id), a.student_id, m.new_id, bool_or(a.present)
FROM legacy.attendance a
JOIN training_map m ON m.old_id = a.training_id
GROUP BY a.student_id, m.new_id;

INSERT INTO public.credit_transaction (id, student_id, amount, payment_type, created_at, training_id, martial_art_id,
                                       transaction_type, period_month, period_year)
SELECT c.id, c.student_id, c.amount, c.payment_type, c.created_at, m.new_id, ma.id,
       CASE
           WHEN c.payment_type IN ('MONTHLY', 'YEARLY') THEN 'PAYMENT'
           WHEN c.description = 'DOBITIE KREDITU'       THEN 'TOP_UP'
           WHEN c.description LIKE 'Vr%'                THEN 'REFUND'
           WHEN c.description LIKE 'Odpo%'              THEN 'DEDUCTION'
       END,
       CASE WHEN c.payment_type = 'MONTHLY' THEN split_part(c.description, '/', 1)::INT END,
       CASE c.payment_type
           WHEN 'MONTHLY' THEN split_part(c.description, '/', 2)::INT
           WHEN 'YEARLY'  THEN c.description::INT
       END
FROM legacy.credit_transaction c
LEFT JOIN training_map m ON m.old_id = c.training_id
JOIN public.martial_art ma ON ma.code = 'WING_TSUN';

-- Ids were copied, so the sequences must continue after them
SELECT setval(pg_get_serial_sequence('public.' || t, 'id'), n)
FROM (
    SELECT 'school' AS t, max(id) AS n FROM public.school
    UNION ALL SELECT 'user_account', max(id) FROM public.user_account
    UNION ALL SELECT 'student', max(id) FROM public.student
    UNION ALL SELECT 'training', max(id) FROM public.training
    UNION ALL SELECT 'attendance', max(id) FROM public.attendance
    UNION ALL SELECT 'credit_transaction', max(id) FROM public.credit_transaction
) x
WHERE n IS NOT NULL;

-- Checks: nothing lost, nothing changed
DO $$
DECLARE
    problems TEXT;
BEGIN
    SELECT string_agg(name || ': ' || old_n || ' -> ' || new_n, '; ') INTO problems
    FROM (
        SELECT 'schools' AS name, (SELECT count(*) FROM legacy.school) AS old_n, (SELECT count(*) FROM public.school) AS new_n
        UNION ALL SELECT 'accounts', (SELECT count(*) FROM legacy.user_account),
            (SELECT count(*) FROM public.user_account u JOIN public.user_role ur ON ur.user_id = u.id)
        UNION ALL SELECT 'students', (SELECT count(*) FROM legacy.student),
            (SELECT count(*) FROM legacy.student o
             JOIN public.student n ON n.id = o.id AND n.school_id = o.school_id
             JOIN public.student_martial_art s ON s.student_id = n.id
             WHERE s.credit = COALESCE(o.credit, 0)
               AND s.grade IS NOT DISTINCT FROM o.grade
               AND s.payment_type IS NOT DISTINCT FROM o.payment_type
               AND s.base_payment_amount IS NOT DISTINCT FROM o.base_payment_amount)
        UNION ALL SELECT 'trainings', (SELECT count(DISTINCT (school_id, date)) FROM legacy.training),
            (SELECT count(*) FROM public.training)
        UNION ALL SELECT 'attendance', (SELECT count(DISTINCT (a.student_id, t.school_id, t.date))
             FROM legacy.attendance a JOIN legacy.training t ON t.id = a.training_id),
            (SELECT count(*) FROM public.attendance)
        UNION ALL SELECT 'present', (SELECT count(DISTINCT (a.student_id, t.school_id, t.date))
             FROM legacy.attendance a JOIN legacy.training t ON t.id = a.training_id WHERE a.present),
            (SELECT count(*) FROM public.attendance WHERE present)
        UNION ALL SELECT 'transactions', (SELECT count(*) FROM legacy.credit_transaction), (SELECT count(*) FROM public.credit_transaction)
        UNION ALL SELECT 'transactions total', (SELECT COALESCE(sum(amount), 0) FROM legacy.credit_transaction),
            (SELECT COALESCE(sum(amount), 0) FROM public.credit_transaction)
        UNION ALL SELECT 'payment periods', (SELECT count(*) FROM legacy.credit_transaction WHERE payment_type IN ('MONTHLY', 'YEARLY')),
            (SELECT count(*) FROM legacy.credit_transaction o JOIN public.credit_transaction n ON n.id = o.id
             WHERE o.description = CASE n.payment_type
                 WHEN 'MONTHLY' THEN lpad(n.period_month::TEXT, 2, '0') || '/' || n.period_year
                 WHEN 'YEARLY'  THEN n.period_year::TEXT END)
    ) c
    WHERE old_n <> new_n;

    IF problems IS NOT NULL THEN
        RAISE EXCEPTION 'Transfer check failed: %', problems;
    END IF;
END $$;

COMMIT;

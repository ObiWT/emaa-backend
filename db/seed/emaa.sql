-- EMAA martial art catalog. Run once after the migrations; safe to repeat.
-- Every organization has its own database and its own seed file,
-- so organization-specific data must not be added to the Flyway migrations.
--   psql -d <database> -f db/seed/emaa.sql

INSERT INTO martial_art (code, name, program_type, color) VALUES
    ('WING_TSUN',      'Wing Tsun',      'CONTINUOUS', 'brown'),
    ('WING_TSUN_KIDS', 'Wing Tsun Kids', 'CONTINUOUS', '#C6A800'),
    ('ESCRIMA',        'Escrima',        'CONTINUOUS', '#2E7D32'),
    ('CHI_KUNG',       'Chi-kung',       'CONTINUOUS', '#1565C0'),
    ('CHANBARA',       'Chanbara',       'CONTINUOUS', '#6A1B9A')
ON CONFLICT (code) DO UPDATE
    SET name = EXCLUDED.name, program_type = EXCLUDED.program_type, color = EXCLUDED.color;

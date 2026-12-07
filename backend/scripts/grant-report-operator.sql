\set ON_ERROR_STOP on
BEGIN;
SELECT id AS operator_id FROM users WHERE email = lower(btrim(:'operator_email'))
\gset
INSERT INTO report_operators (user_id) VALUES (:operator_id) ON CONFLICT DO NOTHING;
COMMIT;

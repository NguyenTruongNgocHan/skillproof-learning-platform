-- Run after 01_postgres_dataset.sql to compare actual rows with the target matrix.
SELECT t.table_name,
       COALESCE(c.reltuples::bigint, 0) AS estimated_rows,
       (SELECT count(*) FROM pg_catalog.pg_class pc
         JOIN pg_catalog.pg_namespace pn ON pn.oid=pc.relnamespace
        WHERE pn.nspname='public' AND pc.relname=t.table_name) AS table_exists
FROM information_schema.tables t
LEFT JOIN pg_catalog.pg_class c ON c.relname=t.table_name
LEFT JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace AND n.nspname='public'
WHERE t.table_schema='public' AND t.table_type='BASE TABLE'
ORDER BY t.table_name;

-- Exact counts for all public base tables (dynamic SQL via psql).
SELECT format('SELECT %L AS table_name, count(*) AS row_count FROM %I.%I;', table_schema||'.'||table_name, table_schema, table_name)
FROM information_schema.tables
WHERE table_schema='public' AND table_type='BASE TABLE'
ORDER BY table_name
\gexec

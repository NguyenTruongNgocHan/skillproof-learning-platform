SKILLPROOF POSTGRESQL DATASET — DEV ONLY

Contents
- 01_postgres_dataset.sql: deterministic INSERT statements for the current V001–V018 schema.
- table_row_targets.csv: requested rows by table and explicit exceptions.
- 90_actual_counts.sql: query actual row counts after import.

Scope
The file inserts a synthetic PostgreSQL cohort for the 124-table frozen schema: target 50 rows per seeded table; question_bank is one shared bank. Course versions and assessments are seeded as drafts, all draft-only content is inserted, then they are published at the end before learning-path items are added, satisfying the course-content lifecycle trigger. The four wallet transaction/ownership tables and credential_proof_job are deferred because they depend on real wallet/Anvil operations and must not contain invented signatures, transaction hashes, receipts, or block numbers. PostgreSQL certificate/credential rows are display fixtures only and are not proof that a credential exists on-chain. Flyway's schema history is platform metadata and is not seeded.
The rows are synthetic display fixtures. They do not represent actual ZaloPay callbacks or chain confirmations. Never treat them as production or acceptance evidence. Run only on a disposable DEV database after Flyway V001–V018 are applied.

Import on Windows CMD
From the extracted folder:

  docker exec -i skillproof-postgres psql -U skillproof -d skillproof -v ON_ERROR_STOP=1 < 01_postgres_dataset.sql
  docker exec -i skillproof-postgres psql -U skillproof -d skillproof -v ON_ERROR_STOP=1 -f /dev/stdin < 90_actual_counts.sql

The first command uses one SQL transaction. On any error PostgreSQL rolls back the complete import. Rows use deterministic UUIDs and INSERT ... ON CONFLICT DO NOTHING, so a completed import can be run again safely.

If the database container has a different name, replace `skillproof-postgres` with the actual PostgreSQL container name. Confirm the migrations are at V018 before importing. Save the output of the count query as the import evidence.

Chain data and proof jobs are intentionally not fabricated. Later, issue/revoke proofs through the actual Anvil contract and reconcile receipt/hash through the backend wallet/proof workflow.

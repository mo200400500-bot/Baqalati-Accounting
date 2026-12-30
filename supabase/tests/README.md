# Supabase database tests

`role_permission_boundaries.test.sql` is a pgTAP integration test. It runs after
the local migration set and rolls its fixtures back at the end. The migration
files dated 2026-12-22, 2026-12-23, and 2026-12-25 remain review drafts; the
test does not authorize or perform a production deployment.

With Docker and the Supabase CLI available, run:

```sh
supabase start
supabase test db
```

The repository's Edge request helper tests use Node 22 and run with:

```sh
node --experimental-test-isolation=none --test supabase/functions/tests/employee_request.test.mjs
```

-- Only loaded from the test classpath into an isolated database.
INSERT INTO provider_batch(batch_id,provider,status,coverage_run_id,activated_at)
VALUES ('10000000-0000-4000-8000-000000000001','highlightly','ACTIVE',
        '10000000-0000-4000-8000-000000000002',now());

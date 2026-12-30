-- Keep historic IDs for favorites. Only rows of the published snapshot are visible.
ALTER TABLE season ADD COLUMN schedule_import bigint REFERENCES import_run;
ALTER TABLE fixture ADD COLUMN schedule_import bigint REFERENCES import_run;
CREATE INDEX fixture_schedule_import ON fixture(schedule_import) WHERE schedule_import IS NOT NULL;

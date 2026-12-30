-- Missing measurements are distinct from a confirmed zero (FR-008).
ALTER TABLE table_row
    ALTER COLUMN goals_for DROP NOT NULL,
    ALTER COLUMN goals_against DROP NOT NULL,
    ALTER COLUMN goal_difference DROP NOT NULL,
    ADD CHECK (goals_for IS NULL OR goals_against IS NULL OR goal_difference IS NOT NULL);

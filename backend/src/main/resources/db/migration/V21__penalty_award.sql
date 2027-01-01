-- Only explicit award decisions. Goals and missed kicks retain their original type.
ALTER TABLE match_event DROP CONSTRAINT match_event_kind_check;
ALTER TABLE match_event ADD CONSTRAINT match_event_kind_check CHECK
    (kind IN ('GOAL','YELLOW_CARD','RED_CARD','SUBSTITUTION','VAR','MISSED_PENALTY','PENALTY_AWARDED'));

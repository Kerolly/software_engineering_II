ALTER TABLE badges
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_by UUID REFERENCES users(id);

-- The caller supplies the authenticated editor in the same update.
-- Seeded rows have no human editor.
CREATE FUNCTION stamp_admin_setting_update() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := statement_timestamp();
    RETURN NEW;
END;
$$;

CREATE TRIGGER stamp_app_setting_update
    BEFORE UPDATE ON app_settings
    FOR EACH ROW WHEN (OLD.* IS DISTINCT FROM NEW.*)
    EXECUTE FUNCTION stamp_admin_setting_update();

CREATE TRIGGER stamp_badge_update
    BEFORE UPDATE ON badges
    FOR EACH ROW WHEN (OLD.* IS DISTINCT FROM NEW.*)
    EXECUTE FUNCTION stamp_admin_setting_update();

INSERT INTO app_settings (key, value, value_type, min_value, max_value)
VALUES
    -- Stardust and scoring
    ('easyXp',                      '10',   'INTEGER', '0', '10000'),
    ('mediumXp',                    '20',   'INTEGER', '0', '10000'),
    ('hardXp',                      '40',   'INTEGER', '0', '10000'),
    ('dailyXpCap',                  '200',  'INTEGER', '0', '10000'),
    ('hintXpPenaltyPercent',        '25',   'INTEGER', '0', '100'),
    ('maxHintsPerProblem',          '3',    'INTEGER', '0', '3'),
    -- Ranks (cumulative XP)
    ('cadetTotalXp',                '0',    'INTEGER', '0', '0'),
    ('pilotTotalXp',                '30',   'INTEGER', '0', NULL),
    ('navigatorTotalXp',            '80',   'INTEGER', '0', NULL),
    ('engineerTotalXp',             '150',  'INTEGER', '0', NULL),
    ('captainTotalXp',              '250',  'INTEGER', '0', NULL),
    ('commanderTotalXp',            '400',  'INTEGER', '0', NULL),
    -- Access
    ('easySolvesToUnlockMedium',    '10',   'INTEGER', '0', NULL),
    ('mediumSolvesToUnlockHard',    '5',    'INTEGER', '0', NULL),
    ('streakFreezeUnlockLevel',     '3',    'INTEGER', '1', '6'),
    ('previousStageSolvedPercent',  '100',  'INTEGER', '0', '100'),
    -- Per-submission and per-user application limits
    ('maxCodeSizeBytes',            '8192', 'INTEGER', '1', '16384'),
    ('submissionsPerUserPerMinute', '5',    'INTEGER', '1', '10')
ON CONFLICT (key) DO NOTHING;

INSERT INTO badges (code, name, description, rule_type, threshold, enabled)
VALUES
    ('KD-01', 'First Launch',     'Solve a problem.',                            'SOLVED_COUNT',     1, TRUE),
    ('KD-02', 'Cadet Training',   'Solve Easy problems.',                        'SOLVED_EASY',     10, TRUE),
    ('KD-03', 'In Orbit',         'Build a streak of consecutive active days.',  'STREAK',           7, TRUE),
    ('KD-04', 'Sharpshooter',     'Solve problems on the first attempt without hints.',
                                                                                 'FIRST_TRY_SOLVED', 5, TRUE),
    ('KD-05', 'Beyond the Belt',  'Solve Medium problems.',                      'SOLVED_MEDIUM',    1, TRUE),
    ('KD-06', 'Mission Complete', 'Solve every problem in a sector.',            'TOPIC_COMPLETED',  1, TRUE)
ON CONFLICT (code) DO NOTHING;

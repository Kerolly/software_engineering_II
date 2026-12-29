-- What an accepted solve gave (XP, rank, badges, unlocks): it cannot be rebuilt later.
ALTER TABLE submissions ADD COLUMN reward JSONB;

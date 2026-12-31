-- The learner catalog continues to read the canonical placement from problems.
-- A full pending placement distinguishes a cleared draft slug from an inherited slug.
CREATE TABLE problem_draft_placements (
    problem_revision_id UUID PRIMARY KEY REFERENCES problem_revisions(id),
    sector_id UUID NOT NULL REFERENCES sectors(id),
    position INTEGER NOT NULL CHECK (position > 0),
    slug TEXT CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

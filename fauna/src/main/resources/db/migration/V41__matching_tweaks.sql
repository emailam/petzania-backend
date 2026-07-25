-- Trigram similarity powers the bio-overlap ranking bonus in findRankedCandidateIds.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Breed now stores an enum name (CatBreed/DogBreed); widen to fit the longer values.
ALTER TABLE pets ALTER COLUMN breed TYPE VARCHAR(64);

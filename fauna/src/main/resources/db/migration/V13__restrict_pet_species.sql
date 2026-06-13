UPDATE pets SET species = 'DOG' WHERE species NOT IN ('CAT', 'DOG');

ALTER TABLE pets ADD CONSTRAINT check_pets_species_enum CHECK (species IN ('CAT', 'DOG'));

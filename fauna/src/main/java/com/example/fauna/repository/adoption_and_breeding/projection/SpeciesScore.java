package com.example.fauna.repository.adoption_and_breeding.projection;

import com.example.fauna.model.enumeration.PetSpecies;

public interface SpeciesScore {
    PetSpecies getSpecies();
    Long getScore();
}

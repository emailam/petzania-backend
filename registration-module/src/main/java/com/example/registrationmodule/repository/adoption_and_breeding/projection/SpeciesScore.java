package com.example.registrationmodule.repository.adoption_and_breeding.projection;

import com.example.registrationmodule.model.enumeration.PetSpecies;

public interface SpeciesScore {
    PetSpecies getSpecies();
    Long getScore();
}

package com.example.registrationmodule.repository.adoption_and_breeding.projection;

public interface PostTypeScore {
    com.example.registrationmodule.model.enumeration.PetPostType getPostType();
    Long getScore();
}
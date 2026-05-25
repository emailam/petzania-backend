package com.example.fauna.repository.adoption_and_breeding.projection;

public interface PostTypeScore {
    com.example.fauna.model.enumeration.PetPostType getPostType();
    Long getScore();
}
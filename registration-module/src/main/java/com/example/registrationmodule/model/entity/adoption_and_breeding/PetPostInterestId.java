package com.example.registrationmodule.model.entity.adoption_and_breeding;

import jakarta.persistence.Embeddable;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class PetPostInterestId implements Serializable {
    private UUID userId;
    private UUID postId;
} 
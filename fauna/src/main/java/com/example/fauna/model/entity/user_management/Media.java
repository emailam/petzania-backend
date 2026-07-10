package com.example.fauna.model.entity.user_management;

import com.example.fauna.model.enumeration.MediaPurpose;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media", indexes = {
        @Index(name = "idx_media_user", columnList = "user_id")
})
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@SQLDelete(sql = "UPDATE media SET deleted_at = now() WHERE media_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Media {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID mediaId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "media_key", length = 255)
    private String key; // S3 key

    @Column(name = "type", length = 50)
    private String type; // Content type like image/jpeg, video/mp4

    @Column(name = "format", length = 10)
    private String format; // jpg, png, mp4, etc.

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", length = 32, nullable = false)
    private MediaPurpose purpose;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(nullable = false, updatable = false)
    private Instant uploadedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}

package org.akira.laptopstore.catalog.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "product_media")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductMedia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "content")
    private byte[] content;

    @Column(name = "storage_key", length = 255)
    private String storageKey;

    @Column(name = "staged_for_r2", nullable = false)
    private boolean stagedForR2;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}

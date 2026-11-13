package com.gsbms.repository;

import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.entity.Document;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Document metadata. File bytes live outside the database and web root. */
@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByApplicationIdAndCurrentTrueOrderByDocumentTypeCodeAsc(
            Long applicationId);

    List<Document> findByApplicationIdOrderByDocumentTypeCodeAscVersionNoDesc(Long applicationId);

    Optional<Document> findByIdAndApplicationId(Long id, Long applicationId);

    Optional<Document> findByApplicationIdAndDocumentTypeCodeAndCurrentTrue(
            Long applicationId, DocumentTypeCode documentTypeCode);

    long countByApplicationIdAndCurrentTrue(Long applicationId);

    long countByStatus(DocumentStatus status);

    boolean existsByStoredFilename(String storedFilename);

    @Query("""
            select coalesce(max(d.versionNo), 0) from Document d
            where d.application.id = :applicationId
              and d.documentTypeCode = :documentTypeCode
            """)
    int findMaxVersionNo(@Param("applicationId") Long applicationId,
                         @Param("documentTypeCode") DocumentTypeCode documentTypeCode);
}
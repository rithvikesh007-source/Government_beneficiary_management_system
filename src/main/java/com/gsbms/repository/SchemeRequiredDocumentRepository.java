package com.gsbms.repository;

import com.gsbms.entity.SchemeRequiredDocument;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Document requirements configured on a scheme. */
@Repository
public interface SchemeRequiredDocumentRepository
        extends JpaRepository<SchemeRequiredDocument, Long> {

    List<SchemeRequiredDocument> findBySchemeIdOrderByDisplayOrderAsc(Long schemeId);

    long countBySchemeId(Long schemeId);
}
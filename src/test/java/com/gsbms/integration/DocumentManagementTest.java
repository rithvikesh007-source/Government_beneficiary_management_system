package com.gsbms.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gsbms.domain.enums.AuditAction;
import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.BeneficiaryStatus;
import com.gsbms.domain.enums.BenefitType;
import com.gsbms.domain.enums.DocumentStatus;
import com.gsbms.domain.enums.DocumentTypeCode;
import com.gsbms.domain.enums.Gender;
import com.gsbms.domain.enums.RoleCode;
import com.gsbms.domain.enums.SchemeStatus;
import com.gsbms.domain.enums.SettingValueType;
import com.gsbms.entity.Application;
import com.gsbms.entity.Beneficiary;
import com.gsbms.entity.Document;
import com.gsbms.entity.Role;
import com.gsbms.entity.Scheme;
import com.gsbms.entity.SchemeRequiredDocument;
import com.gsbms.entity.SystemSetting;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.ApplicationHistoryRepository;
import com.gsbms.repository.ApplicationRepository;
import com.gsbms.repository.AuditEventRepository;
import com.gsbms.repository.BeneficiaryRepository;
import com.gsbms.repository.DocumentRepository;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.repository.RoleRepository;
import com.gsbms.repository.SchemeRepository;
import com.gsbms.repository.SystemSettingRepository;
import com.gsbms.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Phase 7 integration tests: private uploads, magic-byte validation, version
 * supersession, mandatory-document guards, review authorisation, authorised
 * downloads and integrity checks.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gsbms_phase7;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentManagementTest {

    private static final String PASSWORD = "Password@2026";

    /** A minimal but genuine 1x1 PNG. */
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    private final BCryptPasswordEncoder fixtureEncoder = new BCryptPasswordEncoder(4);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserAccountRepository userAccountRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private BeneficiaryRepository beneficiaryRepository;
    @Autowired
    private SchemeRepository schemeRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ApplicationHistoryRepository historyRepository;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditEventRepository auditEventRepository;
    @Autowired
    private SystemSettingRepository systemSettingRepository;

    private Map<RoleCode, Role> roles;
    private UserAccount admin;
    private UserAccount deo;
    private UserAccount deo2;
    private UserAccount verifier;
    private UserAccount verifier2;
    private UserAccount beneficiaryUser1;
    private UserAccount beneficiaryUser2;
    private Beneficiary beneficiary1;
    private Beneficiary beneficiary2;
    private Scheme documentScheme;
    private Scheme plainScheme;

    @BeforeEach
    void setUp() {
        documentRepository.deleteAll();
        historyRepository.deleteAll();
        applicationRepository.deleteAll();
        beneficiaryRepository.deleteAll();
        schemeRepository.deleteAll();
        notificationRepository.deleteAll();
        auditEventRepository.deleteAll();
        userAccountRepository.deleteAll();
        roleRepository.deleteAll();
        systemSettingRepository.deleteAll();

        roles = new EnumMap<>(RoleCode.class);
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.save(new Role(code, code.name(), code.name())));
        }

        admin = createUser("doc.admin", "Doc Admin", RoleCode.ADMINISTRATOR);
        deo = createUser("doc.deo", "Doc Data Entry", RoleCode.DATA_ENTRY_OPERATOR);
        deo2 = createUser("doc.deo2", "Doc Data Entry Two", RoleCode.DATA_ENTRY_OPERATOR);
        verifier = createUser("doc.verifier", "Doc Verifier", RoleCode.VERIFIER);
        verifier2 = createUser("doc.verifier2", "Doc Verifier Two", RoleCode.VERIFIER);
        beneficiaryUser1 = createUser("doc.citizen1", "Doc Citizen One", RoleCode.BENEFICIARY);
        beneficiaryUser2 = createUser("doc.citizen2", "Doc Citizen Two", RoleCode.BENEFICIARY);

        beneficiary1 = createBeneficiary("BEN-2026-8001", "Meera Document", beneficiaryUser1);
        beneficiary2 = createBeneficiary("BEN-2026-8002", "Rohan Document", beneficiaryUser2);

        plainScheme = createScheme("SCH-2026-8001", "Document-free support");

        documentScheme = createScheme("SCH-2026-8002", "Document support");
        documentScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.IDENTITY_PROOF, "Photo identity", true, 1));
        documentScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.BANK_PASSBOOK, "Bank passbook", true, 2));
        documentScheme.addRequiredDocument(new SchemeRequiredDocument(
                DocumentTypeCode.PHOTO, "Passport photo", false, 3));
        documentScheme = schemeRepository.save(documentScheme);
    }

    @Test
    @DisplayName("Uploads are versioned, supersede the previous file and download through the authorised endpoint")
    void uploadSupersedesAndDownloads() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, documentScheme.getId());

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheme.requiredDocuments.length()").value(3))
                .andExpect(jsonPath("$.documents.length()").value(1))
                .andExpect(jsonPath("$.documents[0].documentTypeCode").value("IDENTITY_PROOF"))
                .andExpect(jsonPath("$.documents[0].label").value("Photo identity"))
                .andExpect(jsonPath("$.documents[0].mandatory").value(true))
                .andExpect(jsonPath("$.documents[0].status").value("PENDING"))
                .andExpect(jsonPath("$.documents[0].current").value(true))
                .andExpect(jsonPath("$.documents[0].versionNo").value(1))
                .andExpect(jsonPath("$.documents[0].sha256").isNotEmpty());

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity-new.png", "image/png", PNG)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documents.length()").value(2))
                .andExpect(jsonPath("$.documents[0].versionNo").value(2))
                .andExpect(jsonPath("$.documents[0].current").value(true))
                .andExpect(jsonPath("$.documents[1].versionNo").value(1))
                .andExpect(jsonPath("$.documents[1].current").value(false))
                .andExpect(jsonPath("$.documents[1].status").value("SUPERSEDED"));

        long documentId = currentDocumentId(id, citizen, DocumentTypeCode.IDENTITY_PROOF);
        mockMvc.perform(get("/api/applications/" + id + "/documents/" + documentId + "/download")
                        .session(citizen))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("identity-new.png")));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.DOCUMENT_UPLOADED);
        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.DOCUMENT_DOWNLOADED);
    }

    @Test
    @DisplayName("Unsupported extensions, mismatched content, unconfigured types and oversize files are rejected")
    void uploadValidationIsEnforced() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, documentScheme.getId());

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "notes.txt", "text/plain",
                "plain text".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_NOT_ALLOWED"));

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "fake.pdf", "application/pdf",
                "this is not really a pdf".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_CONTENT_INVALID"));

        upload(id, citizen, DocumentTypeCode.OTHER, "other.png", "image/png", PNG)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_NOT_REQUIRED"));

        systemSettingRepository.save(new SystemSetting("documents.max.size.mb", "1",
                SettingValueType.INT, "Maximum upload size in megabytes."));
        byte[] oversize = new byte[(1024 * 1024) + 1024];
        System.arraycopy(PNG, 0, oversize, 0, PNG.length);

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "large.png", "image/png", oversize)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENT_TOO_LARGE"));

        assertThat(documentRepository.findByApplicationIdOrderByDocumentTypeCodeAscVersionNoDesc(id))
                .isEmpty();
    }

    @Test
    @DisplayName("Mandatory documents must be present to submit and verified to complete verification")
    void mandatoryDocumentsGateSubmissionAndVerification() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, documentScheme.getId());

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MANDATORY_DOCUMENTS_MISSING"));

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MANDATORY_DOCUMENTS_MISSING"));

        upload(id, citizen, DocumentTypeCode.BANK_PASSBOOK, "passbook.png", "image/png", PNG)
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        MockHttpSession verifierSession = login(verifier.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(verifierSession).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_NOT_VERIFIED"));

        long identityId = currentDocumentId(id, verifierSession, DocumentTypeCode.IDENTITY_PROOF);
        long passbookId = currentDocumentId(id, verifierSession, DocumentTypeCode.BANK_PASSBOOK);

        review(id, identityId, verifierSession, "VERIFY", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[?(@.id == " + identityId + ")].status")
                        .value("VERIFIED"));

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_NOT_VERIFIED"));

        review(id, passbookId, verifierSession, "VERIFY", "Passbook matches the applicant.")
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "All mandatory documents verified."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        assertThat(auditEventRepository.findAll()).anyMatch(event ->
                event.getAction() == AuditAction.DOCUMENT_VERIFIED);
    }

    @Test
    @DisplayName("Only the assigned verifier reviews a pending current version and rejection drives correction")
    void reviewAuthorisationAndRejectionCycle() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, documentScheme.getId());
        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isCreated());
        upload(id, citizen, DocumentTypeCode.BANK_PASSBOOK, "passbook.png", "image/png", PNG)
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isOk());

        MockHttpSession verifierSession = login(verifier.getUsername());
        MockHttpSession otherVerifier = login(verifier2.getUsername());
        mockMvc.perform(post("/api/applications/" + id + "/claim-verification")
                        .session(verifierSession).with(csrf()))
                .andExpect(status().isOk());

        long identityId = currentDocumentId(id, verifierSession, DocumentTypeCode.IDENTITY_PROOF);
        long passbookId = currentDocumentId(id, verifierSession, DocumentTypeCode.BANK_PASSBOOK);

        review(id, identityId, otherVerifier, "VERIFY", null)
                .andExpect(status().isForbidden());
        review(id, identityId, verifierSession, "REJECT", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REMARKS_REQUIRED"));

        review(id, identityId, verifierSession, "REJECT",
                "The identity image is unreadable. Please upload a clearer scan.")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[?(@.id == " + identityId + ")].status")
                        .value("REJECTED"));
        review(id, passbookId, verifierSession, "VERIFY", null)
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_NOT_VERIFIED"));

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "REQUEST_CORRECTION",
                                "remarks", "Please replace the identity document."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_CORRECTION"));

        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity-v2.png", "image/png", PNG)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documents[?(@.documentTypeCode == 'IDENTITY_PROOF' "
                        + "&& @.current == true)].versionNo").value(2));

        mockMvc.perform(post("/api/applications/" + id + "/resubmit")
                        .session(citizen).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_VERIFICATION"));

        long replacementId = currentDocumentId(id, verifierSession,
                DocumentTypeCode.IDENTITY_PROOF);
        assertThat(replacementId).isNotEqualTo(identityId);
        review(id, replacementId, verifierSession, "VERIFY", "Replacement is readable.")
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/applications/" + id + "/verification")
                        .session(verifierSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("outcome", "COMPLETE",
                                "remarks", "Corrected document verified."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));
    }

    @Test
    @DisplayName("Downloads are limited to readers of the application and fail on a digest mismatch")
    void downloadScopingAndIntegrity() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, documentScheme.getId());
        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isCreated());
        long documentId = currentDocumentId(id, citizen, DocumentTypeCode.IDENTITY_PROOF);

        MockHttpSession otherCitizen = login(beneficiaryUser2.getUsername());
        mockMvc.perform(get("/api/applications/" + id + "/documents/" + documentId + "/download")
                        .session(otherCitizen))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/applications/" + id + "/documents").session(otherCitizen))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/applications/" + id + "/documents/" + documentId + "/download")
                        .session(login(deo.getUsername())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/applications/" + id + "/documents/" + documentId + "/download")
                        .session(login(admin.getUsername())))
                .andExpect(status().isOk());

        Document document = documentRepository.findById(documentId).orElseThrow();
        document.setSha256("0".repeat(64));
        documentRepository.saveAndFlush(document);

        mockMvc.perform(get("/api/applications/" + id + "/documents/" + documentId + "/download")
                        .session(citizen))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_INTEGRITY_FAILED"));
    }

    @Test
    @DisplayName("Uploads are limited to the owner or creating DEO while the application is editable")
    void uploadOwnershipAndStateAreEnforced() throws Exception {
        MockHttpSession creator = login(deo.getUsername());
        MockHttpSession otherDeo = login(deo2.getUsername());
        MvcResult created = mockMvc.perform(post("/api/applications").session(creator).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", documentScheme.getId(),
                                "beneficiaryId", beneficiary1.getId()))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(created);

        upload(id, otherDeo, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isForbidden());

        MockHttpSession adminSession = login(admin.getUsername());
        upload(id, adminSession, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isForbidden());

        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        upload(id, citizen, DocumentTypeCode.IDENTITY_PROOF, "identity.png", "image/png", PNG)
                .andExpect(status().isCreated());
        upload(id, citizen, DocumentTypeCode.BANK_PASSBOOK, "passbook.png", "image/png", PNG)
                .andExpect(status().isCreated());
        upload(id, creator, DocumentTypeCode.PHOTO, "photo.png", "image/png", PNG)
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/applications/" + id + "/submit").session(citizen).with(csrf()))
                .andExpect(status().isOk());

        upload(id, citizen, DocumentTypeCode.PHOTO, "photo-2.png", "image/png", PNG)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    @DisplayName("A scheme without required documents reports an empty document set")
    void documentFreeSchemeDetailsAreExplicit() throws Exception {
        MockHttpSession citizen = login(beneficiaryUser1.getUsername());
        long id = createDraft(citizen, plainScheme.getId());

        mockMvc.perform(get("/api/applications/" + id).session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheme.requiredDocuments.length()").value(0))
                .andExpect(jsonPath("$.documents.length()").value(0));

        mockMvc.perform(get("/api/applications/" + id + "/documents").session(citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                            */
    /* ------------------------------------------------------------------ */

    private long createDraft(MockHttpSession session, Long schemeId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/applications").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("schemeId", schemeId))))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private org.springframework.test.web.servlet.ResultActions upload(
            long id, MockHttpSession session, DocumentTypeCode type, String filename,
            String contentType, byte[] bytes) throws Exception {
        return mockMvc.perform(multipart("/api/applications/" + id + "/documents")
                .file(new MockMultipartFile("file", filename, contentType, bytes))
                .param("documentType", type.name())
                .session(session)
                .with(csrf()));
    }

    private org.springframework.test.web.servlet.ResultActions review(
            long id, long documentId, MockHttpSession session, String decision, String remarks)
            throws Exception {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("decision", decision);
        if (remarks != null) {
            payload.put("remarks", remarks);
        }
        return mockMvc.perform(post("/api/applications/" + id + "/documents/" + documentId
                        + "/review")
                .session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(payload)));
    }

    private long currentDocumentId(long applicationId, MockHttpSession session,
                                   DocumentTypeCode type) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/applications/" + applicationId
                        + "/documents").session(session))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode documents = objectMapper.readTree(result.getResponse().getContentAsString());
        for (JsonNode document : documents) {
            if (type.name().equals(document.get("documentTypeCode").asText())
                    && document.get("current").asBoolean()) {
                return document.get("id").asLong();
            }
        }
        throw new AssertionError("No current " + type + " document on application "
                + applicationId);
    }

    private long readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asLong();
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private UserAccount createUser(String username, String fullName, RoleCode role) {
        UserAccount account = new UserAccount(username, username + "@example.test",
                fixtureEncoder.encode(PASSWORD), fullName);
        account.addRole(roles.get(role));
        account.setPasswordChangedAt(Instant.now());
        return userAccountRepository.save(account);
    }

    private Beneficiary createBeneficiary(String code, String fullName, UserAccount account) {
        Beneficiary beneficiary = new Beneficiary(code, fullName, LocalDate.of(1991, 4, 12));
        beneficiary.setUserAccount(account);
        beneficiary.setGender(Gender.FEMALE);
        beneficiary.setPhone("987650" + code.substring(code.length() - 4));
        beneficiary.setEmail(code.toLowerCase() + "@example.test");
        beneficiary.setAddressLine("44 Fictional Avenue");
        beneficiary.setDistrict("Coimbatore");
        beneficiary.setState("Tamil Nadu");
        beneficiary.setPincode("641001");
        beneficiary.setAnnualIncome(new BigDecimal("210000.00"));
        beneficiary.setCategory(BeneficiaryCategory.SC);
        beneficiary.setOccupation("Weaver");
        beneficiary.setStatus(BeneficiaryStatus.ACTIVE);
        beneficiary.setCreatedBy(admin);
        return beneficiaryRepository.save(beneficiary);
    }

    private Scheme createScheme(String code, String name) {
        Scheme scheme = new Scheme(code, name);
        scheme.setDescription("Fictional scheme used by document integration tests.");
        scheme.setEligibilityCriteria("Applicants must be fictional residents.");
        scheme.setBenefitDetails("A single fixed benefit.");
        scheme.setBenefitType(BenefitType.CASH);
        scheme.setDefaultBenefitAmount(new BigDecimal("7500.00"));
        scheme.setAllowsInstallments(false);
        scheme.setMaxInstallments(1);
        scheme.setApplicationOpenFrom(LocalDate.now().minusDays(10));
        scheme.setApplicationOpenTo(LocalDate.now().plusDays(10));
        scheme.setStatus(SchemeStatus.ACTIVE);
        scheme.setCreatedBy(admin);
        return schemeRepository.save(scheme);
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

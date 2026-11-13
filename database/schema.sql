-- ===========================================================================
--  GSBMS — complete MySQL 8 schema
-- ===========================================================================
--  Academic prototype. All data loaded into this schema is fictional.
--
--  Apply with the migration account (the runtime account is DML-only):
--      mysql -u gsbms_migrator -p gsbms < database/schema.sql
--
--  WARNING: this script drops and recreates all GSBMS tables. It is intended
--  for development, coursework demonstrations and repeatable test setups.
--  Never run it against a database holding data you need to keep.
--
--  Conventions
--    * InnoDB, utf8mb4 / utf8mb4_0900_ai_ci (case-insensitive uniqueness)
--    * surrogate BIGINT primary keys
--    * enum-like values stored as VARCHAR + CHECK constraints
--    * money as DECIMAL(12,2); timestamps as DATETIME(6) in UTC
--    * BOOLEAN as BIT(1) to match Hibernate's MySQL mapping
--    * append-only history and audit tables
-- ===========================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS audit_events;
DROP TABLE IF EXISTS notifications;
DROP TABLE IF EXISTS benefits;
DROP TABLE IF EXISTS documents;
DROP TABLE IF EXISTS application_history;
DROP TABLE IF EXISTS applications;
DROP TABLE IF EXISTS scheme_required_documents;
DROP TABLE IF EXISTS scheme_eligibility_rules;
DROP TABLE IF EXISTS schemes;
DROP TABLE IF EXISTS beneficiaries;
DROP TABLE IF EXISTS user_role_assignments;
DROP TABLE IF EXISTS user_accounts;
DROP TABLE IF EXISTS roles;
DROP TABLE IF EXISTS system_settings;

SET FOREIGN_KEY_CHECKS = 1;

-- ---------------------------------------------------------------------------
-- 1. roles — fixed lookup of the seven system roles
-- ---------------------------------------------------------------------------
CREATE TABLE roles (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    code        VARCHAR(30)  NOT NULL,
    name        VARCHAR(60)  NOT NULL,
    description VARCHAR(255) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_roles_code (code)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 2. user_accounts — authentication identity and account state
-- ---------------------------------------------------------------------------
CREATE TABLE user_accounts (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    username             VARCHAR(50)  NOT NULL,
    email                VARCHAR(120) NOT NULL,
    password_hash        VARCHAR(60)  NOT NULL,
    full_name            VARCHAR(120) NOT NULL,
    phone                VARCHAR(15)  NULL,
    status               VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    must_change_password BIT(1)       NOT NULL DEFAULT b'0',
    failed_login_attempts INT         NOT NULL DEFAULT 0,
    locked_until         DATETIME(6)  NULL,
    last_login_at        DATETIME(6)  NULL,
    password_changed_at  DATETIME(6)  NULL,
    created_at           DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NOT NULL,
    version              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    UNIQUE KEY uk_user_email (email),
    KEY idx_user_status (status),
    CONSTRAINT chk_user_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'LOCKED'))
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 3. user_role_assignments — many-to-many between users and roles
--    assigned_at / assigned_by support the administrative audit trail.
-- ---------------------------------------------------------------------------
CREATE TABLE user_role_assignments (
    user_account_id BIGINT      NOT NULL,
    role_id         BIGINT      NOT NULL,
    assigned_by     BIGINT      NULL,
    assigned_at     DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_account_id, role_id),
    KEY idx_ura_role (role_id),
    KEY idx_ura_assigned_by (assigned_by),
    CONSTRAINT fk_ura_user FOREIGN KEY (user_account_id)
        REFERENCES user_accounts (id) ON DELETE CASCADE,
    CONSTRAINT fk_ura_role FOREIGN KEY (role_id)
        REFERENCES roles (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ura_assigned_by FOREIGN KEY (assigned_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 4. beneficiaries — citizen records; login link is optional
-- ---------------------------------------------------------------------------
CREATE TABLE beneficiaries (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    beneficiary_code  VARCHAR(20)   NOT NULL,
    user_account_id   BIGINT        NULL,
    full_name         VARCHAR(120)  NOT NULL,
    date_of_birth     DATE          NOT NULL,
    gender            VARCHAR(20)   NOT NULL,
    phone             VARCHAR(15)   NOT NULL,
    email             VARCHAR(120)  NULL,
    address_line      VARCHAR(255)  NOT NULL,
    district          VARCHAR(80)   NOT NULL,
    state             VARCHAR(80)   NOT NULL,
    pincode           VARCHAR(6)    NOT NULL,
    annual_income     DECIMAL(12,2) NOT NULL,
    category          VARCHAR(20)   NOT NULL,
    occupation        VARCHAR(80)   NULL,
    status            VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    registered_at     DATETIME(6)   NOT NULL,
    created_by        BIGINT        NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_beneficiary_code (beneficiary_code),
    UNIQUE KEY uk_beneficiary_user (user_account_id),
    KEY idx_beneficiary_name (full_name),
    KEY idx_beneficiary_phone (phone),
    KEY idx_beneficiary_district (district),
    KEY idx_beneficiary_status (status),
    CONSTRAINT fk_beneficiary_user FOREIGN KEY (user_account_id)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT fk_beneficiary_created_by FOREIGN KEY (created_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT chk_beneficiary_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT chk_beneficiary_category CHECK (category IN ('GENERAL', 'OBC', 'SC', 'ST', 'EWS')),
    CONSTRAINT chk_beneficiary_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_beneficiary_income CHECK (annual_income >= 0)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 5. schemes — scheme catalogue and availability window
-- ---------------------------------------------------------------------------
CREATE TABLE schemes (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    scheme_code            VARCHAR(20)   NOT NULL,
    name                   VARCHAR(150)  NOT NULL,
    description            TEXT          NOT NULL,
    eligibility_criteria   TEXT          NOT NULL,
    benefit_details        TEXT          NOT NULL,
    benefit_type           VARCHAR(30)   NOT NULL,
    default_benefit_amount DECIMAL(12,2) NULL,
    allows_installments    BIT(1)        NOT NULL DEFAULT b'0',
    max_installments       INT           NOT NULL DEFAULT 1,
    application_open_from  DATE          NULL,
    application_open_to    DATE          NULL,
    status                 VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    created_by             BIGINT        NULL,
    created_at             DATETIME(6)   NOT NULL,
    updated_at             DATETIME(6)   NOT NULL,
    version                BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_scheme_code (scheme_code),
    UNIQUE KEY uk_scheme_name (name),
    KEY idx_scheme_status (status),
    CONSTRAINT fk_scheme_created_by FOREIGN KEY (created_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT chk_scheme_status CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_scheme_benefit_type CHECK (benefit_type IN ('CASH', 'KIT', 'SERVICE', 'SCHOLARSHIP')),
    CONSTRAINT chk_scheme_installments CHECK (max_installments >= 1),
    CONSTRAINT chk_scheme_dates CHECK (application_open_from IS NULL
        OR application_open_to IS NULL
        OR application_open_from <= application_open_to)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 6. scheme_eligibility_rules — configurable rules, never hard-coded
-- ---------------------------------------------------------------------------
CREATE TABLE scheme_eligibility_rules (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    scheme_id       BIGINT       NOT NULL,
    field_code      VARCHAR(30)  NOT NULL,
    operator        VARCHAR(10)  NOT NULL,
    value1          VARCHAR(100) NOT NULL,
    value2          VARCHAR(100) NULL,
    failure_message VARCHAR(255) NOT NULL,
    display_order   INT          NOT NULL DEFAULT 0,
    active          BIT(1)       NOT NULL DEFAULT b'1',
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_rule_scheme (scheme_id, active),
    CONSTRAINT fk_rule_scheme FOREIGN KEY (scheme_id)
        REFERENCES schemes (id) ON DELETE CASCADE,
    CONSTRAINT chk_rule_field CHECK (field_code IN
        ('AGE', 'GENDER', 'ANNUAL_INCOME', 'CATEGORY', 'STATE', 'DISTRICT', 'OCCUPATION')),
    CONSTRAINT chk_rule_operator CHECK (operator IN
        ('EQ', 'NEQ', 'GT', 'GTE', 'LT', 'LTE', 'IN', 'BETWEEN'))
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 7. scheme_required_documents — documents a scheme demands per applicant
-- ---------------------------------------------------------------------------
CREATE TABLE scheme_required_documents (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    scheme_id          BIGINT       NOT NULL,
    document_type_code VARCHAR(40)  NOT NULL,
    label              VARCHAR(120) NOT NULL,
    mandatory          BIT(1)       NOT NULL DEFAULT b'1',
    display_order      INT          NOT NULL DEFAULT 0,
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_scheme_document_type (scheme_id, document_type_code),
    CONSTRAINT fk_required_doc_scheme FOREIGN KEY (scheme_id)
        REFERENCES schemes (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 8. applications — the claim and its workflow state
--
--    active_pair is a generated column used with a unique index to guarantee
--    at most one live application per (beneficiary, scheme). MySQL permits
--    repeated NULLs in a unique index, so terminal states do not block a
--    fresh application.
-- ---------------------------------------------------------------------------
CREATE TABLE applications (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    application_no        VARCHAR(24)  NOT NULL,
    beneficiary_id        BIGINT       NOT NULL,
    scheme_id             BIGINT       NOT NULL,
    status                VARCHAR(30)  NOT NULL,
    submitted_at          DATETIME(6)  NULL,
    eligibility_result    VARCHAR(20)  NOT NULL DEFAULT 'NOT_EVALUATED',
    eligibility_checked_at DATETIME(6) NULL,
    eligibility_details   TEXT         NULL,
    beneficiary_snapshot  TEXT         NOT NULL,
    assigned_verifier_id  BIGINT       NULL,
    assigned_officer_id   BIGINT       NULL,
    verified_at           DATETIME(6)  NULL,
    verification_remarks  VARCHAR(1000) NULL,
    reviewed_at           DATETIME(6)  NULL,
    decision_remarks      VARCHAR(1000) NULL,
    decided_by            BIGINT       NULL,
    correction_count      INT          NOT NULL DEFAULT 0,
    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    active_pair TINYINT GENERATED ALWAYS AS (
        CASE WHEN status IN (
            'DRAFT', 'SUBMITTED', 'UNDER_VERIFICATION', 'NEEDS_CORRECTION',
            'VERIFIED', 'UNDER_REVIEW', 'APPROVED', 'PENDING_DISBURSEMENT',
            'PARTIALLY_DISBURSED', 'DISBURSED'
        ) THEN 1 ELSE NULL END
    ) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_no (application_no),
    UNIQUE KEY uk_application_one_active (beneficiary_id, scheme_id, active_pair),
    KEY idx_application_status (status),
    KEY idx_application_beneficiary (beneficiary_id, status),
    KEY idx_application_scheme (scheme_id, status),
    KEY idx_application_verifier (assigned_verifier_id, status),
    KEY idx_application_officer (assigned_officer_id, status),
    KEY idx_application_created (created_at),
    CONSTRAINT fk_application_beneficiary FOREIGN KEY (beneficiary_id)
        REFERENCES beneficiaries (id) ON DELETE RESTRICT,
    CONSTRAINT fk_application_scheme FOREIGN KEY (scheme_id)
        REFERENCES schemes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_application_verifier FOREIGN KEY (assigned_verifier_id)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT fk_application_officer FOREIGN KEY (assigned_officer_id)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT fk_application_decided_by FOREIGN KEY (decided_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT chk_application_status CHECK (status IN (
        'DRAFT', 'SUBMITTED', 'UNDER_VERIFICATION', 'NEEDS_CORRECTION',
        'VERIFIED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED',
        'PENDING_DISBURSEMENT', 'PARTIALLY_DISBURSED', 'DISBURSED',
        'CLOSED', 'WITHDRAWN', 'CANCELLED')),
    CONSTRAINT chk_application_eligibility CHECK (eligibility_result IN
        ('ELIGIBLE', 'INELIGIBLE', 'NOT_EVALUATED')),
    CONSTRAINT chk_application_corrections CHECK (correction_count >= 0)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 9. application_history — append-only workflow timeline
-- ---------------------------------------------------------------------------
CREATE TABLE application_history (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    application_id BIGINT        NOT NULL,
    from_status    VARCHAR(30)   NULL,
    to_status      VARCHAR(30)   NOT NULL,
    action         VARCHAR(40)   NOT NULL,
    remarks        VARCHAR(1000) NULL,
    actor_id       BIGINT        NULL,
    actor_role     VARCHAR(30)   NULL,
    created_at     DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY idx_history_application (application_id, created_at),
    KEY idx_history_actor (actor_id),
    CONSTRAINT fk_history_application FOREIGN KEY (application_id)
        REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_history_actor FOREIGN KEY (actor_id)
        REFERENCES user_accounts (id) ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 10. documents — metadata for files stored outside the web root
--     Older versions stay in the table with is_current = 0.
-- ---------------------------------------------------------------------------
CREATE TABLE documents (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    application_id       BIGINT       NOT NULL,
    document_type_code   VARCHAR(40)  NOT NULL,
    original_filename    VARCHAR(255) NOT NULL,
    stored_filename      VARCHAR(36)  NOT NULL,
    storage_path         VARCHAR(500) NOT NULL,
    content_type         VARCHAR(80)  NOT NULL,
    size_bytes           BIGINT       NOT NULL,
    sha256               VARCHAR(64)  NOT NULL,
    status               VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    is_current           BIT(1)       NOT NULL DEFAULT b'1',
    version_no           INT          NOT NULL DEFAULT 1,
    uploaded_by          BIGINT       NULL,
    verified_by          BIGINT       NULL,
    verified_at          DATETIME(6)  NULL,
    verification_remarks VARCHAR(1000) NULL,
    created_at           DATETIME(6)  NOT NULL,
    updated_at           DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_document_stored_name (stored_filename),
    UNIQUE KEY uk_document_version (application_id, document_type_code, version_no),
    KEY idx_document_application (application_id, is_current),
    KEY idx_document_status (status),
    CONSTRAINT fk_document_application FOREIGN KEY (application_id)
        REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_document_uploaded_by FOREIGN KEY (uploaded_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT fk_document_verified_by FOREIGN KEY (verified_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT chk_document_status CHECK (status IN
        ('PENDING', 'VERIFIED', 'REJECTED', 'SUPERSEDED')),
    CONSTRAINT chk_document_size CHECK (size_bytes > 0),
    CONSTRAINT chk_document_version CHECK (version_no >= 1)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 11. benefits — disbursement instalments against an approved application
-- ---------------------------------------------------------------------------
CREATE TABLE benefits (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    application_id     BIGINT        NOT NULL,
    installment_no     INT           NOT NULL,
    benefit_type       VARCHAR(30)   NOT NULL,
    amount             DECIMAL(12,2) NOT NULL,
    disbursement_date  DATE          NOT NULL,
    payment_status     VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    payment_reference  VARCHAR(80)   NULL,
    remarks            VARCHAR(500)  NULL,
    recorded_by        BIGINT        NOT NULL,
    created_at         DATETIME(6)   NOT NULL,
    updated_at         DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_benefit_installment (application_id, installment_no),
    KEY idx_benefit_status (payment_status),
    KEY idx_benefit_date (disbursement_date),
    CONSTRAINT fk_benefit_application FOREIGN KEY (application_id)
        REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_benefit_recorded_by FOREIGN KEY (recorded_by)
        REFERENCES user_accounts (id) ON DELETE RESTRICT,
    CONSTRAINT chk_benefit_amount CHECK (amount > 0),
    CONSTRAINT chk_benefit_installment CHECK (installment_no >= 1),
    CONSTRAINT chk_benefit_type CHECK (benefit_type IN ('CASH', 'KIT', 'SERVICE', 'SCHOLARSHIP')),
    CONSTRAINT chk_benefit_payment_status CHECK (payment_status IN
        ('PENDING', 'PARTIAL', 'COMPLETED', 'FAILED'))
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 12. notifications — in-app messages for one user
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    user_account_id     BIGINT       NOT NULL,
    type                VARCHAR(40)  NOT NULL,
    title               VARCHAR(150) NOT NULL,
    message             VARCHAR(500) NOT NULL,
    related_entity_type VARCHAR(40)  NULL,
    related_entity_id   BIGINT       NULL,
    is_read             BIT(1)       NOT NULL DEFAULT b'0',
    read_at             DATETIME(6)  NULL,
    created_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_notification_user (user_account_id, is_read, created_at),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_account_id)
        REFERENCES user_accounts (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 13. audit_events — append-only record of security-relevant actions
-- ---------------------------------------------------------------------------
CREATE TABLE audit_events (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    actor_user_id  BIGINT       NULL,
    actor_username VARCHAR(50)  NOT NULL,
    action         VARCHAR(60)  NOT NULL,
    entity_type    VARCHAR(40)  NOT NULL,
    entity_id      VARCHAR(40)  NULL,
    old_value      TEXT         NULL,
    new_value      TEXT         NULL,
    ip_address     VARCHAR(45)  NULL,
    user_agent     VARCHAR(255) NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_entity (entity_type, entity_id),
    KEY idx_audit_actor (actor_user_id),
    KEY idx_audit_created (created_at),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id)
        REFERENCES user_accounts (id) ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- 14. system_settings — administrative configuration
-- ---------------------------------------------------------------------------
CREATE TABLE system_settings (
    setting_key   VARCHAR(80)  NOT NULL,
    setting_value VARCHAR(500) NOT NULL,
    value_type    VARCHAR(20)  NOT NULL,
    description   VARCHAR(255) NULL,
    updated_by    BIGINT       NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (setting_key),
    CONSTRAINT fk_setting_updated_by FOREIGN KEY (updated_by)
        REFERENCES user_accounts (id) ON DELETE SET NULL,
    CONSTRAINT chk_setting_value_type CHECK (value_type IN
        ('STRING', 'INT', 'BOOLEAN', 'DECIMAL'))
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------------
-- Verification queries (run manually after applying):
--   SHOW TABLES;
--   SELECT table_name, table_rows FROM information_schema.tables
--     WHERE table_schema = 'gsbms' ORDER BY table_name;
-- ---------------------------------------------------------------------------
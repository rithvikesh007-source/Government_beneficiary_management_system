-- ===========================================================================
--  GSBMS — database and least-privilege accounts
--  Run once as the MySQL root user:
--     mysql -u root -p < database/00-create-database.sql
--
--  DEVELOPMENT CREDENTIALS ONLY. Change both passwords before any shared or
--  production deployment and supply them through environment variables.
-- ===========================================================================

CREATE DATABASE IF NOT EXISTS gsbms
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

-- Application account: data manipulation only. It cannot alter the schema,
-- which limits the blast radius of a compromised application credential.
CREATE USER IF NOT EXISTS 'gsbms_app'@'localhost'
    IDENTIFIED BY 'App!Dev2026#Gsbms';
GRANT SELECT, INSERT, UPDATE, DELETE, EXECUTE ON gsbms.* TO 'gsbms_app'@'localhost';

-- Migration account: used only to apply database/schema.sql.
CREATE USER IF NOT EXISTS 'gsbms_migrator'@'localhost'
    IDENTIFIED BY 'Migrate!Dev2026#Gsbms';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, EXECUTE
    ON gsbms.* TO 'gsbms_migrator'@'localhost';

FLUSH PRIVILEGES;

-- Verify:
--   SHOW GRANTS FOR 'gsbms_app'@'localhost';
--   SELECT user, host FROM mysql.user WHERE user LIKE 'gsbms%';
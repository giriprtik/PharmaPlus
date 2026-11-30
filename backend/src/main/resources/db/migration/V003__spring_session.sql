-- V003: tables for Spring Session JDBC (HTTP sessions stored in SQL Server).
--
-- FRAMEWORK-OWNED: this is Spring Session's own SQL Server schema (schema-sqlserver.sql),
-- unchanged, because Spring Session's queries depend on these exact names and shapes.
-- It therefore does NOT follow our naming/BaseEntity/no-cascade standards and is excluded
-- from SchemaGuardIntegrationTest. Never add business data here.

CREATE TABLE dbo.SPRING_SESSION (
    PRIMARY_ID              CHAR(36)      NOT NULL,
    SESSION_ID              CHAR(36)      NOT NULL,
    CREATION_TIME           BIGINT        NOT NULL,
    LAST_ACCESS_TIME        BIGINT        NOT NULL,
    MAX_INACTIVE_INTERVAL   INT           NOT NULL,
    EXPIRY_TIME             BIGINT        NOT NULL,
    PRINCIPAL_NAME          VARCHAR(100)  NULL,
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
);

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON dbo.SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON dbo.SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON dbo.SPRING_SESSION (PRINCIPAL_NAME);   -- "log this user out everywhere"

CREATE TABLE dbo.SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID  CHAR(36)        NOT NULL,
    ATTRIBUTE_NAME      VARCHAR(200)    NOT NULL,
    ATTRIBUTE_BYTES     VARBINARY(MAX)  NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    -- Spring Session deletes only from SPRING_SESSION and relies on this cascade. Required, framework-owned.
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID)
        REFERENCES dbo.SPRING_SESSION (PRIMARY_ID) ON DELETE CASCADE
);
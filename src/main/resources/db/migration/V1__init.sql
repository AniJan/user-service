CREATE TABLE customer_organization (
    id         UUID PRIMARY KEY,
    name       VARCHAR(200) NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    version    BIGINT       NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT customer_organization_status_chk CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
CREATE UNIQUE INDEX customer_organization_name_uq ON customer_organization (LOWER(name));

-- "user" is reserved in PostgreSQL
CREATE TABLE app_user (
    id              UUID PRIMARY KEY,            -- = Keycloak user id = JWT "sub"
    name            VARCHAR(200) NOT NULL,
    email           VARCHAR(320) NOT NULL,
    login_time      TIMESTAMPTZ,
    job_title       VARCHAR(200),
    company_name    VARCHAR(200),
    currency_code   CHAR(3)      NOT NULL,
    currency_name   VARCHAR(100) NOT NULL,
    language        VARCHAR(16)  NOT NULL,
    activity_status VARCHAR(16)  NOT NULL,
    role            VARCHAR(16)  NOT NULL,
    customer_org_id UUID REFERENCES customer_organization (id),
    phone_number    VARCHAR(16),
    version         BIGINT       NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT app_user_role_chk CHECK (role IN ('ADMIN', 'CUSTOMER', 'TECHNICIAN')),
    CONSTRAINT app_user_status_chk CHECK (activity_status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE')),
    -- a CUSTOMER always belongs to exactly one organization, nobody else belongs to one
    CONSTRAINT app_user_customer_org_chk CHECK ((role = 'CUSTOMER') = (customer_org_id IS NOT NULL))
);
CREATE INDEX app_user_customer_org_idx ON app_user (customer_org_id);
CREATE UNIQUE INDEX app_user_email_uq ON app_user (LOWER(email));
CREATE INDEX app_user_role_status_idx ON app_user (role, activity_status);

-- Transactional outbox (see platform-common OutboxWriter / OutboxRelay)
CREATE TABLE outbox_event (
    id           BIGSERIAL PRIMARY KEY,
    topic        VARCHAR(200) NOT NULL,
    message_key  VARCHAR(200) NOT NULL,
    payload      TEXT,
    trace_parent VARCHAR(64),                    -- W3C traceparent of the originating request
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
CREATE INDEX outbox_unpublished_idx ON outbox_event (id) WHERE published_at IS NULL;

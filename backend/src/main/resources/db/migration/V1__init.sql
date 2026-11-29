-- Схема данных «ИИ-оператора для УК».
-- Источник истины по заявкам — таблица requests; каналы и целевые системы
-- общаются через интеграционный слой (см. ТЗ §2, §6).

CREATE TABLE requests (
    id                  UUID PRIMARY KEY,                 -- external_request_id из канонического формата
    seq                 BIGSERIAL UNIQUE NOT NULL,        -- номер для журнала (#001257)
    source              VARCHAR(32)  NOT NULL,            -- max | phone | web_form | email
    status              VARCHAR(32)  NOT NULL DEFAULT 'new',
    priority            VARCHAR(16)  NOT NULL DEFAULT 'normal',
    category            VARCHAR(32),
    description         TEXT,
    resident_name       VARCHAR(255),
    resident_phone      VARCHAR(64),
    resident_contact    VARCHAR(255),
    address             TEXT,
    apartment           VARCHAR(32),
    transcript          TEXT,                             -- расшифровка диалога (для звонков)
    metadata            TEXT,                             -- JSON: channel_session_id и прочее
    channel_session_id  VARCHAR(255),
    assignee            VARCHAR(255),
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_requests_source   ON requests (source);
CREATE INDEX idx_requests_status   ON requests (status);
CREATE INDEX idx_requests_created  ON requests (created_at);

CREATE TABLE request_status_history (
    id          BIGSERIAL PRIMARY KEY,
    request_id  UUID        NOT NULL REFERENCES requests (id),
    status      VARCHAR(32) NOT NULL,
    comment     TEXT,
    actor       VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Маршрутизация: канал -> место назначения (ТЗ §6). field_mapping — JSON
-- соответствия полей канона канальным именам (client_name, phone, ...).
CREATE TABLE routing_rules (
    id            BIGSERIAL PRIMARY KEY,
    source        VARCHAR(32) NOT NULL UNIQUE,
    destination   VARCHAR(32) NOT NULL,                 -- database | excel | crm
    enabled       BOOLEAN     NOT NULL DEFAULT TRUE,
    field_mapping TEXT,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Журнал доставок интеграционного слоя (экран «Доставка»).
CREATE TABLE deliveries (
    id              BIGSERIAL PRIMARY KEY,
    request_id      UUID        NOT NULL REFERENCES requests (id),
    destination     VARCHAR(32) NOT NULL,
    status          VARCHAR(16) NOT NULL DEFAULT 'pending',  -- pending | success | error
    error_text      TEXT,
    attempts        INTEGER     NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_attempt_at TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_deliveries_status ON deliveries (status);

-- Состояние диалога канала с жителем (MAX-чат или звонок).
CREATE TABLE channel_sessions (
    id            VARCHAR(255) PRIMARY KEY,             -- channel:contact
    channel       VARCHAR(32) NOT NULL,
    contact       VARCHAR(255),
    resident_name VARCHAR(255),
    state         TEXT,                                 -- JSON состояния автомата
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Показания приборов учёта, принятые каналами (ТЗ: необязательная функция).
CREATE TABLE meter_readings (
    id           BIGSERIAL PRIMARY KEY,
    request_id   UUID REFERENCES requests (id),
    source       VARCHAR(32) NOT NULL,
    address      TEXT,
    apartment    VARCHAR(32),
    meter_type   VARCHAR(64),
    value        NUMERIC(12, 3),
    unit         VARCHAR(16),
    reading_date DATE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Исходящие уведомления жителю о смене статуса (обратный путь, ТЗ §6).
CREATE TABLE outbound_notifications (
    id         BIGSERIAL PRIMARY KEY,
    request_id UUID        NOT NULL REFERENCES requests (id),
    channel    VARCHAR(32) NOT NULL,
    contact    VARCHAR(255),
    message    TEXT        NOT NULL,
    status     VARCHAR(16) NOT NULL DEFAULT 'pending',  -- pending | sent | failed | unsupported
    detail     TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at    TIMESTAMPTZ
);

CREATE INDEX idx_notifications_status ON outbound_notifications (status);

-- Стартовые правила маршрутизации: все каналы -> БД (источник истины),
-- Excel/CRM включаются в экране «Маршрутизация».
INSERT INTO routing_rules (source, destination, enabled, field_mapping) VALUES
    ('max',      'database', TRUE, '{"fields":[{"from":"client_name","to":"resident.name","required":false},{"from":"phone","to":"resident.phone","required":false},{"from":"address","to":"property.address","required":true},{"from":"description","to":"description","required":true}]}'),
    ('phone',    'database', TRUE, '{"fields":[{"from":"client_name","to":"resident.name","required":false},{"from":"phone","to":"resident.phone","required":false},{"from":"address","to":"property.address","required":true},{"from":"description","to":"description","required":true}]}'),
    ('web_form', 'database', TRUE, '{"fields":[{"from":"client_name","to":"resident.name","required":false},{"from":"phone","to":"resident.phone","required":false},{"from":"address","to":"property.address","required":true},{"from":"description","to":"description","required":true}]}'),
    ('email',    'database', TRUE, '{"fields":[{"from":"client_name","to":"resident.name","required":false},{"from":"phone","to":"resident.phone","required":false},{"from":"address","to":"property.address","required":true},{"from":"description","to":"description","required":true}]}');

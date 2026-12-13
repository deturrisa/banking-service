CREATE TABLE IF NOT EXISTS customer (
    id         VARCHAR(10)              NOT NULL,
    name       VARCHAR(255)             NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_customer PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS main_account (
    id             UUID                     NOT NULL,
    customer_id    VARCHAR(10)                      NOT NULL,
    account_number VARCHAR(19)              NOT NULL,
    status         VARCHAR(16)              NOT NULL,
    denomination   VARCHAR(3)               NOT NULL,
    request_id     VARCHAR(64)              NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_main_account PRIMARY KEY (id),
    CONSTRAINT uk_main_account_request_id UNIQUE (request_id),
    CONSTRAINT uk_main_account_customer_id UNIQUE (customer_id),
    CONSTRAINT uk_main_account_account_number UNIQUE (account_number),
    CONSTRAINT ck_main_account_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

CREATE TABLE IF NOT EXISTS goal_account (
    id              UUID                     NOT NULL,
    customer_id     VARCHAR(10)              NOT NULL,
    account_name    VARCHAR(25)              NULL,
    main_account_id UUID                     NOT NULL,
    status          VARCHAR(16)              NOT NULL,
    denomination    VARCHAR(3)               NOT NULL,
    request_id      VARCHAR(64)              NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_goal_account PRIMARY KEY (id),
    CONSTRAINT uk_goal_account_request_id UNIQUE (request_id),
    CONSTRAINT ck_goal_account_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

CREATE TABLE IF NOT EXISTS transaction_snapshot (
    id             UUID                     NOT NULL,
    type           VARCHAR(16)              NOT NULL,
    account_id     UUID                     NOT NULL,
    amount         NUMERIC(19, 2)           NOT NULL,
    operation_type VARCHAR(32)              NOT NULL,
    status         VARCHAR(16)              NOT NULL,
    request_id   VARCHAR(64),
    timestamp      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_transaction_snapshot PRIMARY KEY (id),
    CONSTRAINT uk_transaction_snapshot_request_id_type UNIQUE (request_id, type),
    CONSTRAINT ck_transaction_snapshot_type CHECK (type IN ('CREDIT', 'DEBIT')),
    CONSTRAINT ck_transaction_snapshot_operation_type CHECK (
        operation_type IN (
            'CREATE_MAIN_ACCOUNT',
            'CREATE_GOAL_ACCOUNT',
            'DEPOSIT',
            'WITHDRAW',
            'TRANSFER',
            'CLOSE_GOAL_ACCOUNT'
        )
    ),
    CONSTRAINT ck_transaction_snapshot_status CHECK (status IN ('COMPLETED', 'FAILED', 'REVERSED'))
);

CREATE INDEX IF NOT EXISTS idx_transaction_snapshot_account_id ON transaction_snapshot (account_id);
CREATE INDEX IF NOT EXISTS idx_goal_account_main_account_id ON goal_account (main_account_id);
CREATE INDEX IF NOT EXISTS idx_goal_account_customer_id ON goal_account (customer_id);

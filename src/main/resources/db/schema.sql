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
    account_number VARCHAR(34)              NOT NULL,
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
    account_number  VARCHAR(34)              NOT NULL,
    status          VARCHAR(16)              NOT NULL,
    denomination    VARCHAR(3)               NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_goal_account PRIMARY KEY (id),
    CONSTRAINT uk_goal_account_account_number UNIQUE (account_number),
    CONSTRAINT ck_goal_account_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

CREATE TABLE IF NOT EXISTS transaction_snapshot (
    id             UUID                     NOT NULL,
    type           VARCHAR(16)              NOT NULL,
    account_id     UUID                     NOT NULL,
    amount         NUMERIC(19, 4)           NOT NULL,
    operation_type VARCHAR(32)              NOT NULL,
    status         VARCHAR(16)              NOT NULL,
    request_id   VARCHAR(64),
    timestamp      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_transaction_snapshot PRIMARY KEY (id),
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

CREATE TABLE IF NOT EXISTS account_history (
    id           UUID                     NOT NULL,
    account_id   UUID                     NOT NULL,
    customer_id  VARCHAR(10)                      NOT NULL,
    account_type VARCHAR(16)              NOT NULL,
    status       VARCHAR(16)              NOT NULL,
    timestamp    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_account_history PRIMARY KEY (id),
    CONSTRAINT ck_account_history_account_type CHECK (account_type IN ('MAIN', 'GOAL')),
    CONSTRAINT ck_account_history_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

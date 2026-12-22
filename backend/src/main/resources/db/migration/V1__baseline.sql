-- Baseline schema.
-- User accounts are the first persisted entity; authentication, device, workspace,
-- and synchronization tables are introduced by later migrations.

create table users (
    id            uuid         primary key,
    email         varchar(320) not null,
    password_hash varchar(255) not null,
    display_name  varchar(100) not null,
    status        varchar(20)  not null,
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    constraint chk_users_status check (status in ('ACTIVE', 'DISABLED'))
);

create unique index uq_users_email_lower on users (lower(email));

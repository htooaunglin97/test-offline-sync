-- Identity, devices, refresh sessions, workspaces, memberships, and audit events.

create table devices (
    id           uuid         primary key,
    user_id      uuid         not null references users (id),
    install_id   uuid         not null,
    name         varchar(100),
    platform     varchar(40),
    app_version  varchar(30),
    status       varchar(20)  not null,
    created_at   timestamptz  not null,
    last_seen_at timestamptz  not null,
    revoked_at   timestamptz,
    constraint chk_devices_status check (status in ('ACTIVE', 'REVOKED'))
);

-- One active device per user and browser installation; revoked devices are kept as history,
-- so signing in again after a revocation registers a fresh active device.
create unique index uq_devices_user_install_active on devices (user_id, install_id) where status = 'ACTIVE';
create index ix_devices_user on devices (user_id, created_at);

create table refresh_tokens (
    id             uuid        primary key,
    user_id        uuid        not null references users (id),
    device_id      uuid        not null references devices (id),
    family_id      uuid        not null,
    token_hash     varchar(64) not null,
    created_at     timestamptz not null,
    expires_at     timestamptz not null,
    used_at        timestamptz,
    revoked_at     timestamptz,
    replaced_by_id uuid references refresh_tokens (id),
    constraint uq_refresh_tokens_hash unique (token_hash)
);

create index ix_refresh_tokens_family on refresh_tokens (family_id);
create index ix_refresh_tokens_user_device on refresh_tokens (user_id, device_id);
create index ix_refresh_tokens_expires on refresh_tokens (expires_at);

create table workspaces (
    id            uuid         primary key,
    name          varchar(120) not null,
    owner_user_id uuid         not null references users (id),
    created_at    timestamptz  not null,
    updated_at    timestamptz  not null,
    constraint chk_workspaces_name_not_blank check (char_length(btrim(name)) > 0)
);

create table workspace_members (
    workspace_id uuid        not null references workspaces (id),
    user_id      uuid        not null references users (id),
    role         varchar(20) not null,
    joined_at    timestamptz not null,
    primary key (workspace_id, user_id),
    constraint chk_workspace_members_role check (role in ('OWNER', 'MEMBER'))
);

create index ix_workspace_members_user on workspace_members (user_id);

-- Audit rows intentionally have no foreign keys: security events (for example a failed login
-- or a deleted workspace) must remain recordable and retained independently of domain rows.
create table audit_events (
    id            bigint generated always as identity primary key,
    workspace_id  uuid,
    actor_user_id uuid,
    device_id     uuid,
    action        varchar(80) not null,
    entity_type   varchar(40),
    entity_id     uuid,
    metadata      jsonb       not null default '{}'::jsonb,
    created_at    timestamptz not null
);

create index ix_audit_events_workspace on audit_events (workspace_id, created_at desc);
create index ix_audit_events_actor on audit_events (actor_user_id, created_at desc);

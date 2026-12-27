-- Synchronization core: workspace streams, synced entities, immutable revisions,
-- ordered change feed, idempotency ledger, and conflicts.

create table sync_streams (
    workspace_id      uuid        primary key references workspaces (id),
    last_change_seq   bigint      not null default 0,
    min_available_seq bigint      not null default 0,
    updated_at        timestamptz not null,
    constraint chk_sync_streams_seq_nonnegative check (last_change_seq >= 0 and min_available_seq >= 0),
    constraint chk_sync_streams_min_not_above_last check (min_available_seq <= last_change_seq)
);

-- Workspaces created before M3 need a stream row to participate in sync.
insert into sync_streams (workspace_id, last_change_seq, min_available_seq, updated_at)
select id, 0, 0, now()
from workspaces
on conflict (workspace_id) do nothing;

create table projects (
    id                      uuid         primary key,
    workspace_id            uuid         not null references workspaces (id),
    name                    varchar(120) not null,
    description             text         not null default '',
    archived                boolean      not null default false,
    version                 bigint       not null,
    created_at              timestamptz  not null,
    updated_at              timestamptz  not null,
    created_by              uuid         not null,
    updated_by              uuid         not null,
    last_modified_device_id uuid,
    last_change_seq         bigint       not null,
    constraint chk_projects_name_not_blank check (char_length(btrim(name)) > 0),
    constraint chk_projects_version check (version >= 1),
    constraint uq_projects_id_workspace unique (id, workspace_id)
);

create index ix_projects_workspace_last_change_seq on projects (workspace_id, last_change_seq);
create index ix_projects_workspace_active on projects (workspace_id) where archived = false;

create table work_items (
    id                      uuid         primary key,
    workspace_id            uuid         not null,
    project_id              uuid         not null,
    title                   varchar(200) not null,
    description             text         not null default '',
    status                  varchar(20)  not null,
    priority                varchar(20)  not null,
    assignee_id             uuid,
    due_date                date,
    version                 bigint       not null,
    created_at              timestamptz  not null,
    updated_at              timestamptz  not null,
    deleted_at              timestamptz,
    deleted_by              uuid,
    created_by              uuid         not null,
    updated_by              uuid         not null,
    last_modified_device_id uuid,
    last_change_seq         bigint       not null,
    constraint chk_work_items_title_not_blank check (char_length(btrim(title)) > 0),
    constraint chk_work_items_status check (status in ('TODO', 'IN_PROGRESS', 'BLOCKED', 'DONE')),
    constraint chk_work_items_priority check (priority in ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    constraint chk_work_items_version check (version >= 1),
    constraint fk_work_items_project foreign key (project_id, workspace_id)
        references projects (id, workspace_id),
    -- A non-null assignee must be a member of the same workspace. Tombstones clear assignee_id
    -- (the original value stays in record_revisions) so a member with only deleted items can be removed.
    constraint fk_work_items_assignee foreign key (workspace_id, assignee_id)
        references workspace_members (workspace_id, user_id)
);

create index ix_work_items_workspace_last_change_seq on work_items (workspace_id, last_change_seq);
create index ix_work_items_workspace_project_live on work_items (workspace_id, project_id) where deleted_at is null;
create index ix_work_items_workspace_assignee_live on work_items (workspace_id, assignee_id) where deleted_at is null;
create index ix_work_items_workspace_status_live on work_items (workspace_id, status) where deleted_at is null;

create table record_revisions (
    workspace_id   uuid        not null references workspaces (id),
    entity_type    varchar(30) not null,
    entity_id      uuid        not null,
    version        bigint      not null,
    data           jsonb       not null,
    changed_fields jsonb       not null default '[]'::jsonb,
    deleted        boolean     not null default false,
    operation_id   uuid,
    created_at     timestamptz not null,
    created_by     uuid,
    device_id      uuid,
    primary key (workspace_id, entity_type, entity_id, version),
    constraint chk_record_revisions_entity_type check (entity_type in ('PROJECT', 'WORK_ITEM')),
    constraint chk_record_revisions_version check (version >= 1)
);

create table change_log (
    workspace_id   uuid        not null references workspaces (id),
    seq            bigint      not null,
    entity_type    varchar(30) not null,
    entity_id      uuid        not null,
    entity_version bigint      not null,
    change_type    varchar(10) not null,
    created_at     timestamptz not null,
    primary key (workspace_id, seq),
    constraint chk_change_log_entity_type check (entity_type in ('PROJECT', 'WORK_ITEM')),
    constraint chk_change_log_change_type check (change_type in ('UPSERT', 'DELETE')),
    constraint chk_change_log_entity_version check (entity_version >= 1)
);

create table sync_operations (
    operation_id   uuid        primary key,
    workspace_id   uuid        not null references workspaces (id),
    user_id        uuid        not null,
    device_id      uuid        not null,
    client_seq     bigint,
    operation_type varchar(20) not null,
    entity_type    varchar(30) not null,
    entity_id      uuid        not null,
    base_version   bigint,
    request_hash   varchar(64) not null,
    result         varchar(20) not null,
    result_version bigint,
    response       jsonb       not null,
    received_at    timestamptz not null,
    processed_at   timestamptz not null,
    constraint chk_sync_operations_type check (operation_type in ('CREATE', 'UPDATE', 'DELETE', 'RESOLVE')),
    constraint chk_sync_operations_entity_type check (entity_type in ('PROJECT', 'WORK_ITEM')),
    constraint chk_sync_operations_result check (result in ('APPLIED', 'MERGED', 'CONFLICT', 'REJECTED', 'RESOLVE'))
);

create index ix_sync_operations_device_client_seq on sync_operations (device_id, client_seq);
create index ix_sync_operations_workspace_processed on sync_operations (workspace_id, processed_at);
create index ix_sync_operations_entity on sync_operations (entity_type, entity_id);

create table sync_conflicts (
    id                      uuid        primary key,
    operation_id            uuid        not null unique references sync_operations (operation_id),
    workspace_id            uuid        not null references workspaces (id),
    entity_type             varchar(30) not null,
    entity_id               uuid        not null,
    conflict_type           varchar(30) not null,
    base_version            bigint      not null,
    server_version          bigint      not null,
    conflict_fields         jsonb       not null default '[]'::jsonb,
    base_snapshot           jsonb,
    local_snapshot          jsonb       not null,
    server_snapshot         jsonb       not null,
    status                  varchar(20) not null,
    resolution_operation_id uuid        unique references sync_operations (operation_id),
    resolution              jsonb,
    created_at              timestamptz not null,
    resolved_at             timestamptz,
    resolved_by             uuid,
    constraint chk_sync_conflicts_entity_type check (entity_type in ('PROJECT', 'WORK_ITEM')),
    constraint chk_sync_conflicts_type check (conflict_type in ('FIELD_UPDATE', 'DELETE_UPDATE', 'UPDATE_DELETE', 'BASE_UNAVAILABLE')),
    constraint chk_sync_conflicts_status check (status in ('OPEN', 'RESOLVED'))
);

create index ix_sync_conflicts_open on sync_conflicts (workspace_id, created_at) where status = 'OPEN';
create index ix_sync_conflicts_entity on sync_conflicts (entity_type, entity_id);

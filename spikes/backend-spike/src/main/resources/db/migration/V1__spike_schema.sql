create table spike_records (
    id         uuid primary key,
    title      varchar(200) not null,
    version    bigint       not null,
    created_at timestamptz  not null
);

create table spike_revisions (
    id         uuid primary key,
    record_id  uuid        not null references spike_records (id),
    version    bigint      not null,
    data       jsonb       not null,
    created_at timestamptz not null,
    constraint uq_spike_revision_version unique (record_id, version),
    constraint chk_spike_revision_version check (version >= 1)
);

create table servers (
    id varchar(32) primary key,
    name varchar(128) not null,
    host varchar(64) not null,
    port integer not null,
    minecraft varchar(32) not null,
    loader_type varchar(20) not null,
    loader_version varchar(64),
    memory varchar(16) not null,
    motd text not null default '',
    max_players integer not null,
    whitelist jsonb not null default '[]'::jsonb,
    ops jsonb not null default '[]'::jsonb,
    server_properties jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table server_mods (
    id bigint generated always as identity primary key,
    server_id varchar(32) not null references servers(id) on delete cascade,
    slug varchar(64) not null,
    side varchar(16) not null check (side in ('CLIENT', 'SERVER', 'BOTH')),
    version varchar(64),
    constraint uq_server_mods_server_slug unique (server_id, slug)
);
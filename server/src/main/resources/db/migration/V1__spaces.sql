-- People, as the identity provider names them: id is the token's subject.
create table users (
    id         text primary key,
    username   text not null,
    name       text not null,
    created_at timestamptz not null default now(),
    seen_at    timestamptz not null default now()
);

-- What one module keeps for the people in it. seq is the space's last change.
create table spaces (
    id         text primary key,
    module     text not null,
    kind       text not null,
    title      text not null,
    seq        bigint not null default 0,
    created_by text not null references users (id),
    created_at timestamptz not null default now()
);

-- Every person has one personal space per module.
create unique index spaces_personal on spaces (created_by, module) where kind = 'personal';

create table members (
    space_id  text not null references spaces (id) on delete cascade,
    user_id   text not null references users (id),
    role      text not null check (role in ('owner', 'editor', 'viewer')),
    joined_at timestamptz not null default now(),
    primary key (space_id, user_id)
);

create index members_user on members (user_id);

-- Only the code's hash is kept: the code is shown once, to the owner who made it.
create table invites (
    id         text primary key,
    code_hash  text not null unique,
    space_id   text not null references spaces (id) on delete cascade,
    role       text not null check (role in ('editor', 'viewer')),
    created_by text not null references users (id),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    used_by    text references users (id),
    used_at    timestamptz,
    revoked_at timestamptz
);

create index invites_space on invites (space_id);

-- A module's things: the last write of each wins. A deleted one stays, without data, so the
-- feed tells every phone.
create table entries (
    space_id   text not null references spaces (id) on delete cascade,
    collection text not null,
    entry_id   text not null,
    data       jsonb,
    deleted    boolean not null default false,
    seq        bigint not null,
    updated_by text not null references users (id),
    updated_at timestamptz not null default now(),
    primary key (space_id, collection, entry_id)
);

create index entries_feed on entries (space_id, seq);

-- Files kept for a space, by their content.
create table media (
    id           text primary key,
    space_id     text not null references spaces (id) on delete cascade,
    content_type text not null,
    size         bigint not null,
    sha256       text not null,
    created_by   text not null references users (id),
    created_at   timestamptz not null default now(),
    unique (space_id, sha256)
);

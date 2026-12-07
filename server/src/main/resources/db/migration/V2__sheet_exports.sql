-- Every production sheet export (spec: each export is logged with the file: date, version, trader ID)
create table sheet_export (
    id         bigserial primary key,
    file_id    uuid        not null references design_file (id) on delete cascade,
    version    text        not null,
    trader_id  text,
    created_at timestamptz not null default now()
);

create index sheet_export_file on sheet_export (file_id, created_at desc);

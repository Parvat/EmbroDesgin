-- Machine profiles entered by hand (spec: Machine profile check)
create table machine_profile (
    id               bigserial primary key,
    name             text        not null unique,
    heads            int         not null,
    head_interval_mm numeric     not null,
    needles          int         not null,
    sequin_needles   int         not null,
    frame_x_mm       numeric     not null,
    frame_y_mm       numeric     not null,
    trim_jumps       int         not null,
    created_at       timestamptz not null default now()
);

-- Uploaded DST files with their latest check result (spec: files list)
create table design_file (
    id            uuid primary key,
    name          text        not null unique,
    original_name text        not null,
    stored_path   text        not null,
    size_bytes    int         not null,
    uploaded_at   timestamptz not null,
    profile_id    bigint references machine_profile (id),
    fabric        text,
    stop_colors   text,   -- JSON array of {"color": "#C89B3C", "name": "Gold"}, one per colour stop
    sequin_stops  text,   -- JSON array of 0-based colour stops on a sequin needle
    result        text        not null,
    stitches      int         not null,
    width_mm      numeric     not null,
    height_mm     numeric     not null,
    errors        int         not null,
    warnings      int         not null
);

create index design_file_uploaded on design_file (uploaded_at desc);

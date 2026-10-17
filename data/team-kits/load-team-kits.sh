#!/usr/bin/env bash
set -euo pipefail

TARGET="${1:-}"
DIR="$(cd "$(dirname "$0")" && pwd)"
CSV="${2:-$DIR/team-season-kits.csv}"
HOST="${FIPLY_DEPLOY_HOST:-deploy@62.238.4.89}"
SSH="${FIPLY_SSH:-/c/Windows/System32/OpenSSH/ssh.exe}"
command -v "$SSH" > /dev/null 2>&1 || SSH=ssh

if [[ "$TARGET" != "dev" && "$TARGET" != "prod" ]]; then
    echo "usage: $0 dev|prod [file.csv]" >&2
    exit 64
fi
if [[ ! -s "$CSV" ]]; then
    echo "no kits to load: $CSV is missing or empty" >&2
    exit 66
fi

{
    cat <<'SQL'
\set ON_ERROR_STOP on
\pset pager off
begin;
create temp table team_kit_import (
    team_api_id          bigint,
    team_name            text,
    season_year          integer,
    kit                  text,
    outfield_primary     text,
    outfield_secondary   text,
    outfield_number      text,
    goalkeeper_primary   text,
    goalkeeper_secondary text,
    goalkeeper_number    text,
    outfield_matches     integer,
    goalkeeper_matches   integer,
    source               text
) on commit drop;
copy team_kit_import from stdin with (format csv, header true);
SQL
    tr -d '\r' < "$CSV"
    printf '\\.\n'
    cat <<'SQL'
select count(*) as csv_rows,
       count(*) filter (where outfield_primary is not null or goalkeeper_primary is not null) as with_colours,
       count(*) filter (where not exists (select 1 from teams t where t.api_id = i.team_api_id)) as unknown_teams
from team_kit_import i;

insert into team_season_kits (team_id, season_year, kit,
                              outfield_primary_color, outfield_secondary_color, outfield_number_color,
                              goalkeeper_primary_color, goalkeeper_secondary_color, goalkeeper_number_color)
select t.id, i.season_year, upper(i.kit),
       lower(i.outfield_primary), lower(i.outfield_secondary), lower(i.outfield_number),
       lower(i.goalkeeper_primary), lower(i.goalkeeper_secondary), lower(i.goalkeeper_number)
from team_kit_import i
join teams t on t.api_id = i.team_api_id
where i.outfield_primary is not null or i.goalkeeper_primary is not null
on conflict (team_id, season_year, kit) do update set
    outfield_primary_color     = coalesce(excluded.outfield_primary_color, team_season_kits.outfield_primary_color),
    outfield_secondary_color   = coalesce(excluded.outfield_secondary_color, team_season_kits.outfield_secondary_color),
    outfield_number_color      = coalesce(excluded.outfield_number_color, team_season_kits.outfield_number_color),
    goalkeeper_primary_color   = coalesce(excluded.goalkeeper_primary_color, team_season_kits.goalkeeper_primary_color),
    goalkeeper_secondary_color = coalesce(excluded.goalkeeper_secondary_color, team_season_kits.goalkeeper_secondary_color),
    goalkeeper_number_color    = coalesce(excluded.goalkeeper_number_color, team_season_kits.goalkeeper_number_color),
    updated_at                 = now();

select season_year, kit, count(*) as teams,
       count(outfield_primary_color) as with_outfield,
       count(goalkeeper_primary_color) as with_goalkeeper
from team_season_kits
group by season_year, kit
order by season_year desc, kit desc;
commit;
SQL
} | "$SSH" "$HOST" "cd /srv/fiply-$TARGET && docker compose exec -T postgres psql -U fiply -d fiply"

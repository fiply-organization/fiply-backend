import json
from pathlib import Path

OUT = Path(__file__).parent / "dashboards"
DS = {"type": "prometheus", "uid": "prometheus"}
RI = "$__rate_interval"
APP = 'application="fiply", env="$env"'
API = APP + ', uri!~"/actuator.*"'


class Layout:
    def __init__(self):
        self.y = 0
        self.x = 0
        self.row_height = 0
        self.next_id = 1
        self.panels = []

    def row(self, title):
        self.newline()
        self.panels.append({"type": "row", "title": title, "collapsed": False, "id": self.take_id(),
                            "gridPos": {"h": 1, "w": 24, "x": 0, "y": self.y}, "panels": []})
        self.y += 1

    def newline(self):
        if self.x:
            self.y += self.row_height
            self.x = 0
            self.row_height = 0

    def add(self, panel, w, h):
        if self.x + w > 24:
            self.newline()
        panel["id"] = self.take_id()
        panel["gridPos"] = {"h": h, "w": w, "x": self.x, "y": self.y}
        self.panels.append(panel)
        self.x += w
        self.row_height = max(self.row_height, h)

    def take_id(self):
        current = self.next_id
        self.next_id += 1
        return current


def target(expr, legend="", instant=False, fmt=None):
    t = {"datasource": DS, "expr": expr, "legendFormat": legend or "__auto", "refId": chr(65 + target.count % 26)}
    target.count += 1
    if instant:
        t["instant"] = True
        t["range"] = False
    if fmt:
        t["format"] = fmt
    return t


target.count = 0


def thresholds(steps):
    return {"mode": "absolute", "steps": [{"color": c, "value": v} for v, c in steps]}


def timeseries(title, targets, unit="short", stack=False, description="", minimum=None, fill=10):
    custom = {"lineWidth": 1, "fillOpacity": fill, "showPoints": "never", "spanNulls": True}
    if stack:
        custom["stacking"] = {"mode": "normal", "group": "A"}
    defaults = {"unit": unit, "custom": custom}
    if minimum is not None:
        defaults["min"] = minimum
    return {"type": "timeseries", "title": title, "description": description, "datasource": DS,
            "targets": targets, "fieldConfig": {"defaults": defaults, "overrides": []},
            "options": {"legend": {"displayMode": "table", "placement": "bottom", "calcs": ["mean", "max", "lastNotNull"]},
                        "tooltip": {"mode": "multi", "sort": "desc"}}}


def stat(title, expr, unit="short", steps=None, description="", decimals=None, mappings=None):
    defaults = {"unit": unit, "thresholds": thresholds(steps or [(None, "green")]), "color": {"mode": "thresholds"}}
    if decimals is not None:
        defaults["decimals"] = decimals
    if mappings:
        defaults["mappings"] = mappings
    return {"type": "stat", "title": title, "description": description, "datasource": DS,
            "targets": [target(expr, instant=True)],
            "fieldConfig": {"defaults": defaults, "overrides": []},
            "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                        "colorMode": "background", "graphMode": "none", "textMode": "value", "justifyMode": "center"}}


def gauge(title, expr, unit="percentunit", steps=None, description=""):
    return {"type": "gauge", "title": title, "description": description, "datasource": DS,
            "targets": [target(expr, instant=True)],
            "fieldConfig": {"defaults": {"unit": unit, "min": 0, "max": 1,
                                         "thresholds": thresholds(steps or [(None, "green"), (0.75, "orange"), (0.9, "red")])},
                            "overrides": []},
            "options": {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                        "showThresholdLabels": False, "showThresholdMarkers": True}}


def table(title, expr, columns, description="", unit_overrides=None):
    overrides = []
    for column, unit in (unit_overrides or {}).items():
        overrides.append({"matcher": {"id": "byName", "options": column},
                          "properties": [{"id": "unit", "value": unit}]})
    rename = {"Value": columns[-1]}
    return {"type": "table", "title": title, "description": description, "datasource": DS,
            "targets": [target(expr, instant=True, fmt="table")],
            "fieldConfig": {"defaults": {}, "overrides": overrides},
            "options": {"showHeader": True, "sortBy": [{"displayName": columns[-1], "desc": True}]},
            "transformations": [{"id": "organize", "options": {
                "excludeByName": {"Time": True},
                "indexByName": {name: i for i, name in enumerate(columns[:-1] + ["Value"])},
                "renameByName": rename}},
                {"id": "filterFieldsByName", "options": {"include": {"names": columns}}}]}


def env_variable(query):
    return {"name": "env", "label": "Środowisko", "type": "query", "datasource": DS,
            "query": {"query": query, "refId": "env"}, "definition": query,
            "current": {"selected": True, "text": "prod", "value": "prod"},
            "refresh": 2, "sort": 1, "includeAll": False, "multi": False}


def dashboard(uid, title, layout, variables, tags):
    return {"uid": uid, "title": title, "tags": tags, "timezone": "browser", "editable": False,
            "graphTooltip": 1, "refresh": "30s", "schemaVersion": 41, "version": 1,
            "time": {"from": "now-6h", "to": "now"},
            "templating": {"list": variables}, "annotations": {"list": []}, "links": [
                {"type": "dashboards", "tags": ["fiply"], "asDropdown": False, "includeVars": True,
                 "keepTime": True, "title": "Fiply"}],
            "panels": layout.panels}


def app_dashboard():
    l = Layout()
    l.row("Stan")
    l.add(stat("Instancje backendu", f'count(up{{job="backend", env="$env"}} == 1)',
               steps=[(None, "red"), (1, "green")],
               description="Działające kopie backendu. Podczas wdrożenia blue/green przez chwilę są dwie."), 4, 4)
    l.add(stat("Zapytania / s", f"sum(rate(http_server_requests_seconds_count{{{API}}}[5m]))", unit="reqps",
               decimals=2), 4, 4)
    l.add(stat("Błędy 5xx (5 min)",
               f'sum(rate(http_server_requests_seconds_count{{{API}, status=~"5.."}}[5m])) '
               f'/ sum(rate(http_server_requests_seconds_count{{{API}}}[5m]))',
               unit="percentunit", decimals=2, steps=[(None, "green"), (0.01, "orange"), (0.05, "red")]), 4, 4)
    l.add(stat("p95 czasu odpowiedzi",
               f"histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{{{API}}}[5m])))",
               unit="s", steps=[(None, "green"), (0.5, "orange"), (1.5, "red")]), 4, 4)
    l.add(stat("Zaległe zdarzenia", f'max(events_publications_incomplete{{{APP}}})',
               steps=[(None, "green"), (20, "orange"), (200, "red")],
               description="Publikacje Spring Modulith, których listener jeszcze nie skończył. Rosnąca liczba = listenery nie nadążają albo padają."), 2, 4)
    l.add(stat("Nieudane zdarzenia", f'max(events_publications_failed{{{APP}}})',
               steps=[(None, "green"), (1, "orange"), (10, "red")],
               description="Czekają na ponowienie przez EventPublicationResubmitter."), 2, 4)
    l.add(stat("Uptime", f'min(process_uptime_seconds{{{APP}}})', unit="s"), 4, 4)

    l.row("Ruch HTTP")
    l.add(timeseries("Zapytania / s wg statusu",
                     [target(f"sum by (status) (rate(http_server_requests_seconds_count{{{API}}}[{RI}]))", "{{status}}")],
                     unit="reqps", stack=True), 12, 8)
    l.add(timeseries("Czas odpowiedzi (cały ruch API)",
                     [target(f"histogram_quantile({q}, sum by (le) (rate(http_server_requests_seconds_bucket{{{API}}}[{RI}])))", f"p{int(q * 100)}")
                      for q in (0.5, 0.95, 0.99)], unit="s"), 12, 8)
    l.add(timeseries("Zapytania / s — top 10 endpointów",
                     [target(f"topk(10, sum by (method, uri) (rate(http_server_requests_seconds_count{{{API}}}[{RI}])))", "{{method}} {{uri}}")],
                     unit="reqps"), 12, 9)
    l.add(timeseries("p95 — top 10 najwolniejszych endpointów",
                     [target(f"topk(10, histogram_quantile(0.95, sum by (le, method, uri) (rate(http_server_requests_seconds_bucket{{{API}}}[{RI}]))))", "{{method}} {{uri}}")],
                     unit="s"), 12, 9)
    l.add(table("Endpointy (ostatnia godzina)",
                f"sum by (method, uri) (increase(http_server_requests_seconds_count{{{API}}}[1h]))",
                ["method", "uri", "Zapytania"]), 8, 10)
    l.add(table("Błędy wg endpointu (ostatnia godzina)",
                f'sum by (method, uri, status) (increase(http_server_requests_seconds_count{{{API}, status=~"[45].."}}[1h])) > 0',
                ["method", "uri", "status", "Odpowiedzi"]), 8, 10)
    l.add(table("Wyjątki (ostatnia godzina)",
                f'sum by (uri, exception) (increase(http_server_requests_seconds_count{{{APP}, exception!="none"}}[1h])) > 0',
                ["uri", "exception", "Wystąpienia"]), 8, 10)

    l.row("JVM")
    l.add(timeseries("Sterta", [
        target(f'sum by (instance) (jvm_memory_used_bytes{{{APP}, area="heap"}})', "użyta {{instance}}"),
        target(f'sum by (instance) (jvm_memory_committed_bytes{{{APP}, area="heap"}})', "zarezerwowana {{instance}}"),
        target(f'sum by (instance) (jvm_memory_max_bytes{{{APP}, area="heap"}})', "max {{instance}}")],
        unit="bytes", fill=0), 8, 8)
    l.add(timeseries("Pamięć poza stertą", [
        target(f'sum by (instance, id) (jvm_memory_used_bytes{{{APP}, area="nonheap"}})', "{{id}}")],
        unit="bytes", stack=True), 8, 8)
    l.add(timeseries("CPU", [
        target(f'process_cpu_usage{{{APP}}}', "proces {{instance}}"),
        target(f'system_cpu_usage{{{APP}}}', "kontener {{instance}}")], unit="percentunit", minimum=0), 8, 8)
    l.add(timeseries("Pauzy GC (czas / s)", [
        target(f"sum by (instance, gc) (rate(jvm_gc_pause_seconds_sum{{{APP}}}[{RI}]))", "{{gc}} {{instance}}")],
        unit="s"), 8, 8)
    l.add(timeseries("Wątki", [
        target(f'jvm_threads_live_threads{{{APP}}}', "żywe {{instance}}"),
        target(f'jvm_threads_peak_threads{{{APP}}}', "szczyt {{instance}}"),
        target(f'sum by (instance) (jvm_threads_states_threads{{{APP}, state="blocked"}})', "zablokowane {{instance}}")],
        fill=0), 8, 8)
    l.add(timeseries("Logi WARN / ERROR (na minutę)", [
        target(f'sum by (level) (rate(logback_events_total{{{APP}, level=~"warn|error"}}[{RI}])) * 60', "{{level}}")],
        unit="short", stack=True), 8, 8)

    l.row("Baza danych (pula Hikari)")
    l.add(timeseries("Połączenia", [
        target(f'sum(hikaricp_connections_active{{{APP}}})', "aktywne"),
        target(f'sum(hikaricp_connections_idle{{{APP}}})', "wolne"),
        target(f'sum(hikaricp_connections_pending{{{APP}}})', "czekające wątki"),
        target(f'sum(hikaricp_connections_max{{{APP}}})', "max")], fill=0), 8, 8)
    l.add(timeseries("Czas pobrania połączenia (średnio)", [
        target(f"sum(rate(hikaricp_connections_acquire_seconds_sum{{{APP}}}[{RI}])) / sum(rate(hikaricp_connections_acquire_seconds_count{{{APP}}}[{RI}]))", "pobranie"),
        target(f"sum(rate(hikaricp_connections_usage_seconds_sum{{{APP}}}[{RI}])) / sum(rate(hikaricp_connections_usage_seconds_count{{{APP}}}[{RI}]))", "trzymanie")],
        unit="s"), 8, 8)
    l.add(timeseries("Repozytoria — top 10 wg łącznego czasu", [
        target(f"topk(10, sum by (repository, method) (rate(spring_data_repository_invocations_seconds_sum{{{APP}}}[{RI}])))", "{{repository}}.{{method}}")],
        unit="s", description="Sekundy spędzone w metodzie repozytorium na sekundę zegara — co najbardziej obciąża bazę."), 8, 8)

    l.row("Zadania w tle")
    l.add(timeseries("Pule wątków — zadania w kolejce", [
        target(f'sum by (name) (executor_queued_tasks{{{APP}}})', "{{name}}")],
        description="applicationTaskExecutor = listenery zdarzeń, pushExecutor = push, mailExecutor = poczta."), 8, 8)
    l.add(timeseries("Pule wątków — aktywne wątki", [
        target(f'sum by (name) (executor_active_threads{{{APP}}})', "{{name}}")]), 8, 8)
    l.add(timeseries("Pule wątków — ukończone / min", [
        target(f'sum by (name) (rate(executor_completed_tasks_total{{{APP}}}[{RI}])) * 60', "{{name}}")]), 8, 8)
    l.add(timeseries("Zadania cykliczne — max czas wykonania", [
        target(f'max by (code_function) (tasks_scheduled_execution_seconds_max{{{APP}}})', "{{code_function}}")],
        unit="s", fill=0), 12, 9)
    l.add(table("Zadania cykliczne (ostatnie 24 h)",
                f'sum by (code_namespace, code_function, outcome) (increase(tasks_scheduled_execution_seconds_count{{{APP}}}[24h])) > 0',
                ["code_namespace", "code_function", "outcome", "Wykonania"]), 12, 9)

    l.row("API-Football")
    l.add(stat("Limit dzienny — zostało", f'min(api_football_quota_remaining{{{APP}, window="day"}})',
               steps=[(None, "red"), (500, "orange"), (2000, "green")]), 4, 4)
    l.add(gauge("Limit dzienny — zużyte",
                f'1 - min(api_football_quota_remaining{{{APP}, window="day"}}) / max(api_football_quota_limit{{{APP}, window="day"}})'), 4, 4)
    l.add(stat("Zapytania (24 h)", f'sum(increase(http_client_requests_seconds_count{{{APP}}}[24h]))'), 4, 4)
    l.add(stat("Błędy (24 h)", f'sum(increase(http_client_requests_seconds_count{{{APP}, outcome!="SUCCESS"}}[24h])) or vector(0)',
               steps=[(None, "green"), (1, "orange"), (50, "red")]), 4, 4)
    l.add(stat("Limit minutowy — zostało", f'min(api_football_quota_remaining{{{APP}, window="minute"}})',
               steps=[(None, "red"), (5, "orange"), (20, "green")]), 4, 4)
    l.add(stat("p95 czasu odpowiedzi",
               f"histogram_quantile(0.95, sum by (le) (rate(http_client_requests_seconds_bucket{{{APP}}}[30m])))",
               unit="s", steps=[(None, "green"), (2, "orange"), (5, "red")]), 4, 4)
    l.add(timeseries("Zapytania / min wg endpointu", [
        target(f'sum by (uri) (rate(http_client_requests_seconds_count{{{APP}}}[{RI}])) * 60', "{{uri}}")],
        stack=True), 12, 8)
    l.add(timeseries("Limit dzienny — zostało", [
        target(f'min(api_football_quota_remaining{{{APP}, window="day"}})', "zostało"),
        target(f'max(api_football_quota_limit{{{APP}, window="day"}})', "limit")], fill=0), 12, 8)
    l.add(timeseries("Odpowiedzi wg statusu", [
        target(f'sum by (status) (rate(http_client_requests_seconds_count{{{APP}}}[{RI}])) * 60', "{{status}}")],
        stack=True), 12, 8)
    l.add(timeseries("p95 czasu odpowiedzi wg endpointu", [
        target(f"histogram_quantile(0.95, sum by (le, uri) (rate(http_client_requests_seconds_bucket{{{APP}}}[{RI}])))", "{{uri}}")],
        unit="s"), 12, 8)

    l.row("Cache")
    l.add(timeseries("Trafienia w cache", [
        target(f'sum by (cache) (rate(cache_gets_total{{{APP}, result="hit"}}[{RI}])) / sum by (cache) (rate(cache_gets_total{{{APP}}}[{RI}]))', "{{cache}}")],
        unit="percentunit", minimum=0), 12, 8)
    l.add(timeseries("Odczyty cache / s", [
        target(f'sum by (cache, result) (rate(cache_gets_total{{{APP}}}[{RI}]))', "{{cache}} {{result}}")],
        unit="ops"), 12, 8)

    l.row("Powiadomienia push")
    l.add(stat("Wysłane (24 h)", f'sum(increase(push_deliveries_total{{{APP}, outcome="sent"}}[24h])) or vector(0)',
               description="Wiadomości przyjęte przez Firebase. Licznik działa od wdrożenia z 2026-11-03."), 6, 4)
    l.add(stat("Wysłane (7 dni)", f'sum(increase(push_deliveries_total{{{APP}, outcome="sent"}}[7d])) or vector(0)'), 6, 4)
    l.add(stat("Nieudane (24 h)", f'sum(increase(push_deliveries_total{{{APP}, outcome="failed"}}[24h])) or vector(0)',
               steps=[(None, "green"), (1, "orange"), (20, "red")],
               description="Firebase odrzucił wiadomość z innego powodu niż martwe urządzenie — szczegóły w logach FcmPushSender."), 6, 4)
    l.add(stat("Skasowane urządzenia (24 h)", f'sum(increase(push_deliveries_total{{{APP}, outcome="unregistered"}}[24h])) or vector(0)',
               description="Tokeny, które Firebase zgłosił jako nieznane (odinstalowana aplikacja), więc usunęliśmy je z device_tokens."), 6, 4)
    l.add(timeseries("Pushe / min wg wyniku", [
        target(f'sum by (outcome) (rate(push_deliveries_total{{{APP}}}[{RI}])) * 60', "{{outcome}}")],
        stack=True), 12, 8)
    l.add(timeseries("Wysłane / min wg platformy", [
        target(f'sum by (platform) (rate(push_deliveries_total{{{APP}, outcome="sent"}}[{RI}])) * 60', "{{platform}}")],
        stack=True), 12, 8)

    variables = [env_variable('label_values(up{job="backend"}, env)')]
    return dashboard("fiply-app", "Fiply — aplikacja", l, variables, ["fiply"])


def infra_dashboard():
    l = Layout()
    host_net = 'device!~"lo|veth.*|br-.*|docker.*"'
    l.row("Serwer")
    l.add(gauge("CPU", f'1 - avg(rate(node_cpu_seconds_total{{mode="idle"}}[5m]))'), 4, 5)
    l.add(gauge("Pamięć", "1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes"), 4, 5)
    l.add(gauge("Dysk /", '1 - node_filesystem_avail_bytes{mountpoint="/"} / node_filesystem_size_bytes{mountpoint="/"}',
                steps=[(None, "green"), (0.7, "orange"), (0.85, "red")]), 4, 5)
    l.add(stat("Load (1 min)", "node_load1", decimals=2,
               steps=[(None, "green"), (3, "orange"), (6, "red")]), 4, 5)
    l.add(stat("Wolny dysk /", 'node_filesystem_avail_bytes{mountpoint="/"}', unit="bytes"), 4, 5)
    l.add(stat("Uptime serwera", "time() - node_boot_time_seconds", unit="s"), 4, 5)
    l.add(timeseries("CPU serwera", [
        target(f'sum by (mode) (rate(node_cpu_seconds_total{{mode!="idle"}}[{RI}])) / scalar(count(node_cpu_seconds_total{{mode="idle"}}))', "{{mode}}")],
        unit="percentunit", stack=True), 8, 8)
    l.add(timeseries("Pamięć serwera", [
        target("node_memory_MemTotal_bytes - node_memory_MemAvailable_bytes", "użyta"),
        target("node_memory_MemTotal_bytes", "całość"),
        target("node_memory_SwapTotal_bytes - node_memory_SwapFree_bytes", "swap")], unit="bytes", fill=0), 8, 8)
    l.add(timeseries("Sieć serwera", [
        target(f"sum(rate(node_network_receive_bytes_total{{{host_net}}}[{RI}]))", "przychodzące"),
        target(f"-sum(rate(node_network_transmit_bytes_total{{{host_net}}}[{RI}]))", "wychodzące")], unit="Bps"), 8, 8)

    l.row("Kontenery ($env)")
    l.add(timeseries("CPU kontenerów", [
        target(f'sum by (service) (rate(container_cpu_usage_seconds_total{{env="$env", service!=""}}[{RI}]))', "{{service}}")],
        unit="percentunit", description="1.0 = jeden pełny rdzeń."), 12, 9)
    l.add(timeseries("Pamięć kontenerów (working set)", [
        target(f'sum by (service) (container_memory_working_set_bytes{{env="$env", service!=""}})', "{{service}}")],
        unit="bytes"), 12, 9)
    l.add(table("Pamięć względem limitu",
                f'max by (service) (container_memory_working_set_bytes{{env="$env", service!=""}} / (container_spec_memory_limit_bytes{{env="$env", service!=""}} > 0))',
                ["service", "Użycie limitu"], unit_overrides={"Użycie limitu": "percentunit"}), 12, 8)
    l.add(timeseries("Sieć kontenerów", [
        target(f'sum by (service) (rate(container_network_receive_bytes_total{{env="$env", service!=""}}[{RI}]))', "{{service}} ↓"),
        target(f'-sum by (service) (rate(container_network_transmit_bytes_total{{env="$env", service!=""}}[{RI}]))', "{{service}} ↑")],
        unit="Bps"), 12, 8)

    l.row("PostgreSQL ($env)")
    pg = 'env="$env", datname="fiply"'
    l.add(stat("Postgres", 'max(pg_up{env="$env"})', steps=[(None, "red"), (1, "green")],
               mappings=[{"type": "value", "options": {"0": {"text": "DOWN"}, "1": {"text": "UP"}}}]), 4, 4)
    l.add(stat("Rozmiar bazy", f'max(pg_database_size_bytes{{{pg}}})', unit="bytes"), 4, 4)
    l.add(stat("Połączenia", f'max(pg_stat_database_numbackends{{{pg}}})'), 4, 4)
    l.add(stat("Cache hit",
               f'sum(rate(pg_stat_database_blks_hit{{{pg}}}[30m])) / (sum(rate(pg_stat_database_blks_hit{{{pg}}}[30m])) + sum(rate(pg_stat_database_blks_read{{{pg}}}[30m])))',
               unit="percentunit", decimals=2, steps=[(None, "red"), (0.9, "orange"), (0.98, "green")]), 4, 4)
    l.add(stat("Deadlocki (24 h)", f'sum(increase(pg_stat_database_deadlocks{{{pg}}}[24h])) or vector(0)',
               steps=[(None, "green"), (1, "red")]), 4, 4)
    l.add(stat("Rollbacki (1 h)", f'sum(increase(pg_stat_database_xact_rollback{{{pg}}}[1h])) or vector(0)',
               steps=[(None, "green"), (50, "orange")]), 4, 4)
    l.add(timeseries("Transakcje / s", [
        target(f'sum(rate(pg_stat_database_xact_commit{{{pg}}}[{RI}]))', "commit"),
        target(f'sum(rate(pg_stat_database_xact_rollback{{{pg}}}[{RI}]))', "rollback")], unit="ops"), 8, 8)
    l.add(timeseries("Wiersze / s", [
        target(f'sum(rate(pg_stat_database_tup_fetched{{{pg}}}[{RI}]))', "odczytane"),
        target(f'sum(rate(pg_stat_database_tup_inserted{{{pg}}}[{RI}]))', "wstawione"),
        target(f'sum(rate(pg_stat_database_tup_updated{{{pg}}}[{RI}]))', "zmienione"),
        target(f'sum(rate(pg_stat_database_tup_deleted{{{pg}}}[{RI}]))', "skasowane")], unit="ops"), 8, 8)
    l.add(timeseries("Rozmiar bazy", [
        target(f'max(pg_database_size_bytes{{{pg}}})', "fiply")], unit="bytes"), 8, 8)

    l.row("Redis ($env)")
    rd = 'env="$env"'
    l.add(stat("Redis", f'max(redis_up{{{rd}}})', steps=[(None, "red"), (1, "green")],
               mappings=[{"type": "value", "options": {"0": {"text": "DOWN"}, "1": {"text": "UP"}}}]), 4, 4)
    l.add(gauge("Pamięć względem maxmemory", f'max(redis_memory_used_bytes{{{rd}}}) / max(redis_memory_max_bytes{{{rd}}})',
                description="Redis ma noeviction: przy 100% odmawia zapisów."), 4, 4)
    l.add(stat("Klucze", f'sum(redis_db_keys{{{rd}}})'), 4, 4)
    l.add(stat("Klienci", f'max(redis_connected_clients{{{rd}}})'), 4, 4)
    l.add(stat("Hit ratio",
               f'sum(rate(redis_keyspace_hits_total{{{rd}}}[30m])) / (sum(rate(redis_keyspace_hits_total{{{rd}}}[30m])) + sum(rate(redis_keyspace_misses_total{{{rd}}}[30m])))',
               unit="percentunit", decimals=1), 4, 4)
    l.add(stat("Odrzucone połączenia (24 h)", f'sum(increase(redis_rejected_connections_total{{{rd}}}[24h])) or vector(0)',
               steps=[(None, "green"), (1, "red")]), 4, 4)
    l.add(timeseries("Komendy / s", [
        target(f'sum(rate(redis_commands_processed_total{{{rd}}}[{RI}]))', "komendy")], unit="ops"), 12, 8)
    l.add(timeseries("Pamięć Redisa", [
        target(f'max(redis_memory_used_bytes{{{rd}}})', "użyta"),
        target(f'max(redis_memory_max_bytes{{{rd}}})', "maxmemory")], unit="bytes", fill=0), 12, 8)

    l.row("Caddy (wszystkie domeny)")
    l.add(timeseries("Zapytania / s wg domeny", [
        target(f'sum by (host) (rate(caddy_http_request_duration_seconds_count[{RI}]))', "{{host}}")],
        unit="reqps", stack=True), 8, 8)
    l.add(timeseries("Odpowiedzi 4xx/5xx wg domeny", [
        target(f'sum by (host, code) (rate(caddy_http_request_duration_seconds_count{{code=~"[45].."}}[{RI}]))', "{{host}} {{code}}")],
        unit="reqps"), 8, 8)
    l.add(timeseries("p95 czasu odpowiedzi wg domeny", [
        target(f'histogram_quantile(0.95, sum by (le, host) (rate(caddy_http_request_duration_seconds_bucket[{RI}])))', "{{host}}")],
        unit="s"), 8, 8)

    l.row("Cele zbierania")
    l.add(table("Stan celów Prometheusa", "up", ["job", "env", "instance", "Działa"]), 24, 8)

    variables = [env_variable('label_values(pg_up, env)')]
    return dashboard("fiply-infra", "Fiply — infrastruktura", l, variables, ["fiply"])


LOKI = {"type": "loki", "uid": "loki"}
BACKEND = 'env="$env", service="backend"'
ACCESS = 'env="$env", service="caddy-access"'


def loki_target(expr, legend="", instant=False):
    t = {"datasource": LOKI, "expr": expr, "legendFormat": legend, "refId": chr(65 + target.count % 26),
         "queryType": "instant" if instant else "range"}
    target.count += 1
    return t


def logs(title, expr, description=""):
    return {"type": "logs", "title": title, "description": description, "datasource": LOKI,
            "targets": [loki_target(expr)],
            "options": {"showTime": True, "wrapLogMessage": True, "prettifyLogMessage": False,
                        "enableLogDetails": True, "dedupStrategy": "none", "sortOrder": "Descending"}}


def loki_timeseries(title, targets, description=""):
    return {"type": "timeseries", "title": title, "description": description, "datasource": LOKI,
            "targets": targets,
            "fieldConfig": {"defaults": {"unit": "short", "custom": {
                "drawStyle": "bars", "fillOpacity": 60, "lineWidth": 1, "stacking": {"mode": "normal", "group": "A"}}},
                "overrides": [{"matcher": {"id": "byName", "options": "ERROR"},
                               "properties": [{"id": "color", "value": {"mode": "fixed", "fixedColor": "red"}}]},
                              {"matcher": {"id": "byName", "options": "WARN"},
                               "properties": [{"id": "color", "value": {"mode": "fixed", "fixedColor": "orange"}}]}]},
            "options": {"legend": {"displayMode": "list", "placement": "bottom"},
                        "tooltip": {"mode": "multi", "sort": "desc"}}}


def loki_table(title, expr, columns, description=""):
    return {"type": "table", "title": title, "description": description, "datasource": LOKI,
            "targets": [loki_target(expr, instant=True)],
            "fieldConfig": {"defaults": {}, "overrides": []},
            "options": {"showHeader": True, "sortBy": [{"displayName": columns[-1], "desc": True}]},
            "transformations": [{"id": "labelsToFields", "options": {}},
                                {"id": "organize", "options": {"excludeByName": {"Time": True},
                                                               "renameByName": {"Value": columns[-1]}}}]}


def logs_dashboard():
    l = Layout()
    l.row("Backend ($env)")
    l.add(loki_timeseries("Ostrzeżenia i błędy na minutę", [
        loki_target(f'sum by (level) (count_over_time({{{BACKEND}, level=~"WARN|ERROR"}} [1m]))', "{{level}}")],
        description="Linie WARN i ERROR z logu backendu. Każdy ERROR na prod wysyła maila (alert „Błędy w logach backendu”)."),
        24, 6)
    l.add(logs("Błędy i ostrzeżenia",
               f'{{{BACKEND}, level=~"WARN|ERROR"}} |= "$szukaj"',
               description="Stacktrace jest sklejony z linią błędu. Kliknij „req=…”, żeby zobaczyć wszystkie linie tego żądania."),
          24, 12)
    l.add(logs("Cały log backendu", f'{{{BACKEND}}} |= "$szukaj"',
               description="Wszystkie kolory blue/green razem; log starego koloru zostaje tu po wdrożeniu."), 24, 14)

    l.row("Ruch z zewnątrz — access log Caddy'ego ($env)")
    l.add(loki_table("Najaktywniejsze adresy IP w wybranym zakresie",
                     f'topk(15, sum by (ip, site) (count_over_time({{{ACCESS}}} | json ip="request.client_ip" [$__range])))',
                     ["ip", "site", "Zapytania"],
                     description="Kto najczęściej puka. Sprawdzenia UptimeRobota nie trafiają do logu."), 12, 10)
    l.add(loki_table("Najczęstsze odpowiedzi 4xx/5xx",
                     f'topk(15, sum by (status, uri) (count_over_time({{{ACCESS}}} | json status="status", uri="request.uri" | status >= 400 [$__range])))',
                     ["status", "uri", "Liczba"]), 12, 10)
    l.add(logs("Żądania z błędem (4xx/5xx)",
               f'{{{ACCESS}}} | json status="status" | status >= 400 |= "$szukaj"'), 24, 10)
    l.add(logs("Cały access log", f'{{{ACCESS}}} |= "$szukaj"',
               description="Ciasteczka, Authorization i parametr token są zamaskowane. Adres IP to dana osobowa: retencja 30 dni."),
          24, 12)

    l.row("Pozostałe kontenery ($env)")
    l.add(logs("Postgres, Redis, Caddy, monitoring", f'{{env="$env", service!~"backend|caddy-access"}} |= "$szukaj"'),
          24, 12)

    variables = [
        {"name": "env", "label": "Środowisko", "type": "custom", "query": "prod,dev",
         "current": {"selected": True, "text": "prod", "value": "prod"},
         "options": [{"selected": True, "text": "prod", "value": "prod"},
                     {"selected": False, "text": "dev", "value": "dev"}],
         "includeAll": False, "multi": False},
        {"name": "szukaj", "label": "Szukaj (np. id żądania, userId, apiId)", "type": "textbox", "query": "",
         "current": {"text": "", "value": ""}},
    ]
    return dashboard("fiply-logs", "Fiply — logi", l, variables, ["fiply"])


def main():
    OUT.mkdir(exist_ok=True)
    for build, name in ((app_dashboard, "fiply-app.json"), (infra_dashboard, "fiply-infra.json"),
                        (logs_dashboard, "fiply-logs.json")):
        target.count = 0
        text = json.dumps(build(), ensure_ascii=False, indent=2) + "\n"
        (OUT / name).write_text(text, encoding="utf-8", newline="\r\n")
        print(f"wrote {OUT / name}")


if __name__ == "__main__":
    main()

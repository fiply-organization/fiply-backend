import json
import re
import sys
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent
CONTRACT = ROOT.parent / "build" / "openapi.json"

FOLDER_ORDER = [
    "Auth", "Account", "Avatars", "Sports", "Competitions", "Fixtures", "Predictions", "Prediction history",
    "Season markets", "Scoring rules", "Groups", "Leaderboard", "Rank", "Profile stats", "Achievements",
    "Friends", "Blocks", "Notification settings", "Devices", "Moderation", "Admin",
]

ENVIRONMENTS = {
    "local": {"baseUrl": "http://localhost:8080", "competitionId": "1001", "fixtureId": "2488662", "season": "2026"},
    "dev": {"baseUrl": "https://dev-api.fiply.app", "competitionId": "1001", "fixtureId": "2488662", "season": "2026"},
    "prod": {"baseUrl": "https://api.fiply.app", "competitionId": "140", "fixtureId": "1635666", "season": "2026"},
}

SHARED_VARIABLES = {
    "email": "",
    "code": "",
    "userId": "",
    "groupId": "",
    "memberId": "",
    "sportId": "football",
    "exportToken": "",
    "accessToken": "",
    "refreshToken": "",
    "accessTokenExpiresAt": "",
}

TOKEN_SECRETS = {"accessToken", "refreshToken"}

BODY_OVERRIDES = {
    ("post", "/api/auth/email/start"): {"email": "{{email}}"},
    ("post", "/api/auth/email/verify"): {"email": "{{email}}", "code": "{{code}}"},
    ("post", "/api/auth/refresh"): {"refreshToken": "{{refreshToken}}"},
    ("post", "/api/auth/logout"): {"refreshToken": "{{refreshToken}}"},
}

QUERY_VARIABLES = {
    "leagueApiId": "{{competitionId}}",
    "competition": "{{competitionId}}",
    "season": "{{season}}",
    "groupId": "{{groupId}}",
}

PRE_REQUEST = r"""
const store = pm.environment.name ? pm.environment : pm.collectionVariables;
const isAuthCall = pm.request.url.toString().includes('/api/auth/');
const refreshToken = store.get('refreshToken');
const expiresAt = Number(store.get('accessTokenExpiresAt') || 0);

if (!isAuthCall && refreshToken && Date.now() > expiresAt - 30000) {
    pm.sendRequest({
        url: pm.variables.replaceIn('{{baseUrl}}') + '/api/auth/refresh',
        method: 'POST',
        header: { 'Content-Type': 'application/json' },
        body: { mode: 'raw', raw: JSON.stringify({ refreshToken }) }
    }, (error, response) => {
        if (error || response.code !== 200) {
            store.unset('accessToken');
            store.unset('refreshToken');
            store.unset('accessTokenExpiresAt');
            console.warn('Fiply: the session could not be refreshed, sign in again with Auth > 1 and 2');
            return;
        }
        const tokens = response.json();
        store.set('accessToken', tokens.accessToken);
        store.set('refreshToken', tokens.refreshToken);
        store.set('accessTokenExpiresAt', String(Date.now() + tokens.expiresIn * 1000));
        console.log('Fiply: access token refreshed');
    });
}
""".strip()

TESTS = r"""
const store = pm.environment.name ? pm.environment : pm.collectionVariables;
const url = pm.request.url.toString();

if (url.includes('/api/auth/') && pm.response.code === 200) {
    const tokens = pm.response.json();
    if (tokens.accessToken) {
        store.set('accessToken', tokens.accessToken);
        store.set('refreshToken', tokens.refreshToken);
        store.set('accessTokenExpiresAt', String(Date.now() + tokens.expiresIn * 1000));
        const claims = JSON.parse(atob(tokens.accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
        store.set('userId', claims.sub);
        console.log('Fiply: signed in as ' + claims.sub + ' with roles ' + (claims.roles || []).join(', '));
    }
}

if (url.includes('/api/auth/logout') && pm.response.code === 204) {
    store.unset('accessToken');
    store.unset('refreshToken');
    store.unset('accessTokenExpiresAt');
}
""".strip()


def lines(script):
    return script.splitlines()


def resolve(spec, schema):
    seen = 0
    while schema and "$ref" in schema and seen < 20:
        name = schema["$ref"].split("/")[-1]
        schema = spec["components"]["schemas"][name]
        seen += 1
    return schema or {}


def example_of(spec, schema, depth=0):
    schema = resolve(spec, schema)
    if depth > 6:
        return None
    if "example" in schema:
        return schema["example"]
    if "default" in schema:
        return schema["default"]
    if "enum" in schema:
        return schema["enum"][0]
    for combinator in ("oneOf", "anyOf", "allOf"):
        if combinator in schema:
            if combinator == "allOf":
                merged = {}
                for part in schema["allOf"]:
                    value = example_of(spec, part, depth + 1)
                    if isinstance(value, dict):
                        merged.update(value)
                return merged
            return example_of(spec, schema[combinator][0], depth + 1)
    kind = schema.get("type")
    if isinstance(kind, list):
        kind = next((k for k in kind if k != "null"), None)
    if kind == "object" or "properties" in schema:
        return {name: example_of(spec, prop, depth + 1) for name, prop in schema.get("properties", {}).items()}
    if kind == "array":
        return [example_of(spec, schema.get("items", {}), depth + 1)]
    if kind == "integer":
        return schema.get("minimum", 1)
    if kind == "number":
        return schema.get("minimum", 1.0)
    if kind == "boolean":
        return False
    fmt = schema.get("format")
    if fmt == "uuid":
        return "00000000-0000-0000-0000-000000000000"
    if fmt == "date-time":
        return "2026-10-13T18:00:00Z"
    if fmt == "date":
        return "2026-10-13"
    if fmt == "email":
        return "{{email}}"
    return "string"


def path_variable(path, name):
    if name == "id" and path.startswith("/api/fixtures/"):
        return "fixtureId"
    if name == "id" and path.startswith("/api/competitions/"):
        return "competitionId"
    if name == "id" and path.startswith("/api/sports/"):
        return "sportId"
    if name == "token":
        return "exportToken"
    return name


def describe(operation):
    parts = [operation.get("description", "").strip()]
    responses = operation.get("responses", {})
    codes = [f"- **{code}** {resp.get('description', '').strip()}" for code, resp in sorted(responses.items())]
    if codes:
        parts.append("Responses:\n" + "\n".join(codes))
    return "\n\n".join(p for p in parts if p)


def request_item(spec, path, method, operation):
    public = operation.get("security") == []
    variables = []
    raw_path = path
    for param in operation.get("parameters", []):
        if param.get("in") == "path":
            var = path_variable(path, param["name"])
            raw_path = raw_path.replace("{" + param["name"] + "}", ":" + param["name"])
            variables.append({
                "key": param["name"],
                "value": "{{" + var + "}}",
                "description": param.get("description", ""),
            })
    query = []
    headers = []
    for param in operation.get("parameters", []):
        schema = resolve(spec, param.get("schema", {}))
        if param.get("in") == "query":
            name = param["name"]
            value = QUERY_VARIABLES.get(name)
            if value is None:
                sample = param.get("example", schema.get("example", schema.get("default")))
                if sample is None and "enum" in schema:
                    sample = schema["enum"][0]
                value = "" if sample is None else str(sample).lower() if isinstance(sample, bool) else str(sample)
            description = param.get("description", "")
            if "enum" in schema:
                description = (description + " One of: " + ", ".join(map(str, schema["enum"]))).strip()
            query.append({
                "key": name,
                "value": value,
                "description": description,
                "disabled": not param.get("required", False),
            })
        elif param.get("in") == "header" and param["name"] == "Accept-Language":
            headers.append({"key": "Accept-Language", "value": "pl", "description": param.get("description", "")})

    segments = [s for s in raw_path.strip("/").split("/")]
    url = {
        "raw": "{{baseUrl}}" + raw_path + ("?" + "&".join(f"{q['key']}={q['value']}" for q in query if not q["disabled"])
                                           if any(not q["disabled"] for q in query) else ""),
        "host": ["{{baseUrl}}"],
        "path": segments,
    }
    if query:
        url["query"] = query
    if variables:
        url["variable"] = variables

    request = {
        "method": method.upper(),
        "header": headers,
        "url": url,
        "description": describe(operation),
    }
    if public:
        request["auth"] = {"type": "noauth"}

    body_spec = operation.get("requestBody", {}).get("content", {})
    if (method, path) in BODY_OVERRIDES:
        body = BODY_OVERRIDES[(method, path)]
    elif "application/json" in body_spec:
        body = example_of(spec, body_spec["application/json"].get("schema", {}))
    else:
        body = None
    if body is not None:
        request["header"].append({"key": "Content-Type", "value": "application/json"})
        request["body"] = {"mode": "raw", "raw": json.dumps(body, indent=2, ensure_ascii=False),
                           "options": {"raw": {"language": "json"}}}
    elif "multipart/form-data" in body_spec:
        props = resolve(spec, body_spec["multipart/form-data"].get("schema", {})).get("properties", {})
        request["body"] = {"mode": "formdata", "formdata": [
            {"key": name, "type": "file" if resolve(spec, prop).get("format") == "binary" else "text", "src": []}
            for name, prop in props.items()
        ]}

    name = operation.get("summary") or f"{method.upper()} {path}"
    return {"name": name, "request": request, "response": []}


def auth_sort_key(item):
    order = ["/api/auth/email/start", "/api/auth/email/verify", "/api/auth/social", "/api/auth/refresh",
             "/api/auth/logout"]
    path = "/" + "/".join(item["request"]["url"]["path"])
    return order.index(path) if path in order else len(order)


def number_auth(items):
    items.sort(key=auth_sort_key)
    for index, item in enumerate(items, start=1):
        item["name"] = f"{index}. {item['name']}"
    return items


def build(spec):
    folders = {}
    for path, methods in spec["paths"].items():
        for method, operation in methods.items():
            if method not in ("get", "post", "put", "patch", "delete"):
                continue
            tag = (operation.get("tags") or ["Other"])[0]
            folders.setdefault(tag, []).append(request_item(spec, path, method, operation))

    ordered = [t for t in FOLDER_ORDER if t in folders] + sorted(t for t in folders if t not in FOLDER_ORDER)
    tag_descriptions = {t["name"]: t.get("description", "") for t in spec.get("tags", [])}
    items = []
    for tag in ordered:
        requests = folders[tag]
        if tag == "Auth":
            requests = number_auth(requests)
        else:
            requests.sort(key=lambda r: ("/".join(r["request"]["url"]["path"]), r["request"]["method"]))
        items.append({"name": tag, "description": tag_descriptions.get(tag, ""), "item": requests})

    return {
        "info": {
            "_postman_id": str(uuid.uuid5(uuid.NAMESPACE_URL, "https://api.fiply.app/postman")),
            "name": "Fiply API",
            "description": (
                "Generated from the backend's OpenAPI contract by postman/generate_collection.py.\n\n"
                "Pick an environment (local, dev, prod), set `email`, run **Auth > 1** and paste the code from the "
                "email into `code`, then run **Auth > 2**. The tokens are stored in the environment and every "
                "other request sends them; an expired access token is refreshed before the request goes out."
            ),
            "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
        },
        "auth": {"type": "bearer", "bearer": [{"key": "token", "value": "{{accessToken}}", "type": "string"}]},
        "event": [
            {"listen": "prerequest", "script": {"type": "text/javascript", "exec": lines(PRE_REQUEST)}},
            {"listen": "test", "script": {"type": "text/javascript", "exec": lines(TESTS)}},
        ],
        "variable": [{"key": "baseUrl", "value": ENVIRONMENTS["dev"]["baseUrl"]}],
        "item": items,
    }


def environment(name, values):
    merged = {**SHARED_VARIABLES, **values}
    return {
        "id": str(uuid.uuid5(uuid.NAMESPACE_URL, f"https://api.fiply.app/postman/{name}")),
        "name": f"Fiply {name}",
        "values": [
            {"key": key, "value": value, "type": "secret" if key in TOKEN_SECRETS else "default", "enabled": True}
            for key, value in merged.items()
        ],
        "_postman_variable_scope": "environment",
    }


def main():
    if not CONTRACT.exists():
        sys.exit(f"{CONTRACT} is missing; run ./gradlew test first, the contract is exported by the tests")
    spec = json.loads(CONTRACT.read_text(encoding="utf-8"))
    collection = build(spec)
    (ROOT / "fiply.postman_collection.json").write_text(
        json.dumps(collection, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for name, values in ENVIRONMENTS.items():
        (ROOT / f"fiply-{name}.postman_environment.json").write_text(
            json.dumps(environment(name, values), indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    count = sum(len(folder["item"]) for folder in collection["item"])
    print(f"{count} requests in {len(collection['item'])} folders, {len(ENVIRONMENTS)} environments")


if __name__ == "__main__":
    main()

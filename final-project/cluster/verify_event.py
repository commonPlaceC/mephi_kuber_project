"""Follow one new ingress request through Elasticsearch and Jaeger.

Run inside the Minikube Docker-driver VM. The node curl client can reach Service IPs.
"""
import json
import secrets
import subprocess
import time
import urllib.parse
import urllib.request

def run(*args):
    return subprocess.check_output(args, text=True).strip()

def service(namespace, name):
    return run("kubectl", "-n", namespace, "get", "service", name,
               "-o", "jsonpath={.spec.clusterIP}")

context = run("kubectl", "config", "current-context")
node = run("kubectl", "get", "nodes", "-l", "node-role.kubernetes.io/control-plane",
           "-o", "jsonpath={.items[0].metadata.name}")
ingress = run("minikube", "-p", context, "ip")
es = service("telemetry", "elasticsearch")
jaeger = service("dispatch", "jaeger")
trace = secrets.token_hex(16)
headers = {"Host": "dispatch.test", "traceparent": f"00-{trace}-{secrets.token_hex(8)}-01"}
endpoint = f"http://{ingress}/api/sentiment?" + urllib.parse.urlencode({"text":"Courier lost my parcel"})
with urllib.request.urlopen(urllib.request.Request(endpoint, headers=headers), timeout=5) as response:
    label = json.load(response)["sentiment"]
    replica = response.headers["X-Replica"]
print(f"Ingress    {label} · {replica}", flush=True)
print(f"Trace ID   {trace}", flush=True)

def internal_json(url, *args):
    raw = run("docker", "exec", node, "curl", "--max-time", "3", "-sS", *args, url)
    return json.loads(raw)

selector = {"query": {"term": {"traceId": trace}}}
for attempt in range(25):
    docs = internal_json(f"http://{es}:9200/dispatch-events/_search", "-H",
                         "Content-Type: application/json", "-d", json.dumps(selector))
    events = [hit["_source"] for hit in docs["hits"]["hits"]
              if hit["_source"].get("replica") == replica and hit["_source"].get("sentiment") == label]
    traces = internal_json(f"http://{jaeger}:16686/api/traces/{trace}").get("data") or []
    spans = {s["spanID"]: s for t in traces for s in t["spans"] if s["traceID"] == trace}
    matched = next((e for e in events if e.get("spanId") in spans), None)
    if matched:
        print(f"ES event   {matched['message']} · {matched['sentiment']}")
        print(f"Jaeger     {spans[matched['spanId']]['operationName']}")
        print(f"Span ID    {matched['spanId']} (journal and trace)")
        break
    time.sleep(1)
else:
    raise SystemExit("Matching event and server span were not observed within the polling interval")

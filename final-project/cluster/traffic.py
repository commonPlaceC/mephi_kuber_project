"""Bounded HTTP load for the local Minikube Ingress. Run inside its Linux VM."""
import argparse
import collections
import concurrent.futures
import threading
import time
import urllib.parse
import urllib.request

parser = argparse.ArgumentParser()
parser.add_argument("ingress_ip")
parser.add_argument("--seconds", type=int, default=110)
parser.add_argument("--rps", type=int, default=50)
args = parser.parse_args()
if not 1 <= args.seconds <= 240 or not 1 <= args.rps <= 100:
    parser.error("Use 1..240 seconds and 1..100 requests per second")
words = "delivery was excellent and quick " * 18
url = f"http://{args.ingress_ip}/api/sentiment?" + urllib.parse.urlencode({"text": words})
counts = collections.Counter()
lock = threading.Lock()
threads = 8
start = time.monotonic()

def client(number):
    request = urllib.request.Request(url, headers={"Host": "dispatch.test"})
    for slot in range(number, args.seconds * args.rps, threads):
        due = start + slot / args.rps
        if time.monotonic() > start + args.seconds:
            break
        time.sleep(max(0, due - time.monotonic()))
        try:
            with urllib.request.urlopen(request, timeout=3) as response:
                response.read()
                result = str(response.status)
        except OSError as error:
            result = type(error).__name__
        with lock:
            counts[result] += 1

with concurrent.futures.ThreadPoolExecutor(threads) as pool:
    list(pool.map(client, range(threads)))
print("HTTP responses:", dict(counts))

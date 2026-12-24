"""Integration checks against a fresh isolated PostgreSQL database and running API."""
import json
import os
import urllib.request
import urllib.error
from decimal import Decimal

base = "http://127.0.0.1:8080/api/"
token = os.environ["APP_TOKEN"]

def call(path, data=None, expected=200, authenticated=True):
    headers = {"Content-Type": "application/json"}
    if authenticated:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(base + path,
        data=None if data is None else json.dumps(data).encode(), headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            code, body = response.status, response.read()
    except urllib.error.HTTPError as error:
        code, body = error.code, error.read()
    assert code == expected, (path, code, expected, body)
    return json.loads(body)

def stock(sku):
    return next(p["stock"] for p in call("products") if p["sku"] == sku)

call("products", expected=401, authenticated=False)
for sku in ["CI-A", "CI-B"]:
    call("products", {"sku": sku, "name": "Fictional product " + sku}, 201)
call("movements", {"sku":"CI-A","kind":"PURCHASE","quantity":8}, 201)
call("movements", {"sku":"CI-B","kind":"PURCHASE","quantity":1}, 201)
call("movements", {"sku":"CI-B","kind":"SALE","quantity":2}, 409)
quote = call("quotes", {"reference":"Fictional quote", "lines":[
    {"sku":"CI-A","quantity":3,"unitPaise":12550},
    {"sku":"CI-B","quantity":2,"unitPaise":7500}
]}, 201)
assert quote["totalPaise"] == 52650
assert stock("CI-A") == 8 and stock("CI-B") == 1
call(f"quotes/{quote['id']}/convert", {}, 409)
assert stock("CI-A") == 8 and stock("CI-B") == 1
assert not call("invoices")
assert next(q for q in call("quotes") if q["id"]==quote["id"])["status"]=="OPEN"
call("movements", {"sku":"CI-B","kind":"PURCHASE","quantity":1}, 201)
invoice = call(f"quotes/{quote['id']}/convert", {}, 201)
assert invoice["quoteId"] == quote["id"] and invoice["totalPaise"] == 52650
assert stock("CI-A")==5 and stock("CI-B")==0
call(f"quotes/{quote['id']}/convert", {}, 409)
assert stock("CI-A")==5 and stock("CI-B")==0
assert len(call("invoices"))==1
assert next(q for q in call("quotes") if q["id"]==quote["id"])["status"]=="INVOICED"
call("quotes", {"reference":"duplicate", "lines":[
    {"sku":"CI-A","quantity":1,"unitPaise":1},{"sku":"CI-A","quantity":1,"unitPaise":1}
]}, 400)
print("Auth, stock, quote pricing, rollback and conversion checks passed")

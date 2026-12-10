"""Reference parser for UAE bank card SMS and notifications."""
import json
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
TEMPLATES = [dict(t, rx=re.compile(t["pattern"], re.S)) for t in json.loads((HERE / "templates.json").read_text())]
HOLD = re.compile(r"TEMPORARY HOLD|PRE-?AUTH", re.I)


def num(s):
    """Handles 1,234.50 and 4.920.00 (dot as thousands separator)."""
    if not s:
        return None
    s = s.replace(",", "")
    if s.count(".") > 1:
        head, _, tail = s.rpartition(".")
        s = head.replace(".", "") + "." + tail
    return float(s)


def parse(sms):
    for t in TEMPLATES:
        m = t["rx"].search(sms)
        if not m:
            continue
        d = {k: v for k, v in m.groupdict().items() if v}
        if "merchant2" in d:
            d["merchant"] = d.pop("merchant2")
        for k in ("amount", "available", "total_due", "min_due"):
            if k in d:
                d[k] = num(d[k])
        d.setdefault("currency", "AED")
        d["bank"], d["type"] = t["bank"], t["type"]
        if d["type"] == "purchase" and HOLD.search(d.get("merchant", "")):
            d["type"] = "auth_hold"
        d["counts_as_spend"] = d["type"] == "purchase"
        return d
    return None


if __name__ == "__main__":
    for block in sys.stdin.read().split("\n\n"):
        block = block.strip()
        if block:
            print(json.dumps(parse(block), ensure_ascii=False) if parse(block) else "UNPARSED: " + block[:60])

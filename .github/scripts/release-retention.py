"""Retire superseded ChairPlay downloads, preserving per-asset counters."""
import base64
import json
import os
import re
import subprocess
import time
from datetime import datetime, timedelta, timezone

REPO = os.environ["GH_REPO"]
ROOT = f"repos/{REPO}"
STATS_BRANCH = "release-download-stats"
STATS_PATH = "release-downloads.json"
DRY_RUN = os.environ.get("DRY_RUN", "true").lower() != "false"
RETENTION = timedelta(hours=24)
BINARY = re.compile(r"^ChairPlay-\d+\.\d+\.\d+(?:-[a-z]+\d+)?-(?:setup\.exe|portable\.zip)$")
MANAGED = re.compile(BINARY.pattern[:-1] + r"(?:\.sha256)?$")


def api(path, method="GET", payload=None, paginate=False):
    cmd = ["gh", "api", "--method", method, path]
    if paginate:
        cmd += ["--paginate", "--slurp"]
    if payload is not None:
        cmd += ["--input", "-"]
    result = subprocess.run(
        cmd, input=json.dumps(payload) if payload is not None else None,
        capture_output=True, text=True, check=True,
    )
    return json.loads(result.stdout) if result.stdout.strip() else None


def pages(path):
    return [item for page in api(path, paginate=True) for item in page]


def published_at(release):
    return datetime.fromisoformat(release["published_at"].replace("Z", "+00:00"))


def releases():
    result = pages(f"{ROOT}/releases?per_page=100")
    return [r for r in result if not r["draft"] and r["published_at"]]


def plan(items, latest, now):
    stable = sorted(
        (r for r in items if not r["prerelease"]),
        key=lambda r: (published_at(r), r["id"]), reverse=True,
    )
    # Never prune if the designated latest differs from the newest stable release.
    if not stable or stable[0]["id"] != latest["id"]:
        raise RuntimeError("Latest stable release does not match publication order")
    version = latest["tag_name"].removeprefix("v")
    required = {f"ChairPlay-{version}-{suffix}" for suffix in ("setup.exe", "portable.zip")}
    available = {a["name"] for a in latest["assets"] if a["state"] == "uploaded" and a["size"] > 0}
    if not required <= available:
        raise RuntimeError("Latest release is missing its installer or portable ZIP")
    return [
        (r, a) for index, r in enumerate(stable)
        if index > 0 and (index > 1 or now - published_at(latest) >= RETENTION)
        and not r.get("immutable", False)
        for a in r["assets"] if MANAGED.fullmatch(a["name"])
    ]


def observe(ledger, release, asset):
    key = str(asset["id"])
    previous = ledger.get(key, {})
    ledger[key] = {
        "tag": release["tag_name"], "name": asset["name"],
        "download_count": max(previous.get("download_count", 0), asset["download_count"]),
        "digest": asset.get("digest"), "size": asset["size"],
    }


def summarize(ledger):
    installer = sum(a["download_count"] for a in ledger.values()
                    if BINARY.fullmatch(a["name"]) and a["name"].endswith("-setup.exe"))
    portable = sum(a["download_count"] for a in ledger.values()
                   if BINARY.fullmatch(a["name"]) and a["name"].endswith("-portable.zip"))
    total = installer + portable
    display = str(total) if total < 1000 else f"{total / 1000:.3g}k"
    if total >= 1_000_000:
        display = f"{total / 1_000_000:.3g}M"
    return {"total": total, "installer": installer, "portable": portable,
            "display": display, "assets": ledger}


def load_stats():
    file = api(f"{ROOT}/contents/{STATS_PATH}?ref={STATS_BRANCH}")
    return json.loads(base64.b64decode(file["content"])), file["sha"]


def save_stats(ledger):
    previous, sha = load_stats()
    # Preserve counters even if an earlier cleanup failed or an asset has disappeared.
    for key, old in previous["assets"].items():
        if key not in ledger or old["download_count"] > ledger[key]["download_count"]:
            ledger[key] = old
    data = summarize(ledger)
    history = previous.get("history", [])
    if data == {k: v for k, v in previous.items() if k != "history"}:
        return
    # Every change of the totals as [unix time, installer, portable]: chairplay.app/download/stats/ draws downloads
    # per hour and day from it, as GitHub keeps no history of its counters.
    if not history or history[-1][1:] != [data["installer"], data["portable"]]:
        history = history + [[int(time.time()), data["installer"], data["portable"]]]
    data["history"] = history
    encoded = base64.b64encode((json.dumps(data, indent=2, sort_keys=True) + "\n").encode()).decode()
    api(f"{ROOT}/contents/{STATS_PATH}", "PUT", {
        "message": "Update release download statistics", "content": encoded,
        "branch": STATS_BRANCH, "sha": sha,
    })


def main():
    stats, _ = load_stats()
    ledger = stats["assets"]
    items = releases()
    latest = api(f"{ROOT}/releases/latest")
    candidates = plan(items, latest, datetime.now(timezone.utc))
    for release in items:
        for asset in release["assets"]:
            observe(ledger, release, asset)
    for release, asset in candidates:
        print(f"{'Would retire' if DRY_RUN else 'Eligible'}: {release['tag_name']} / {asset['name']}")
    print(f"Application downloads: {summarize(ledger)['total']}")
    if DRY_RUN:
        return
    save_stats(ledger)
    for release, asset in candidates:
        # Recheck before every deletion: a newly published or manually promoted release
        # must not accidentally lose its downloads.
        current = releases()
        current_latest = api(f"{ROOT}/releases/latest")
        eligible = {(r["id"], a["id"]) for r, a in plan(current, current_latest, datetime.now(timezone.utc))}
        if (release["id"], asset["id"]) not in eligible:
            print("Skipping asset: retention eligibility changed")
            continue
        fresh = api(f"{ROOT}/releases/assets/{asset['id']}")
        if fresh["name"] != asset["name"]:
            raise RuntimeError("Asset name changed during retention")
        observe(ledger, release, fresh)
        save_stats(ledger)
        api(f"{ROOT}/releases/assets/{asset['id']}", "DELETE")
        print(f"Retired {asset['name']}")


if __name__ == "__main__":
    main()

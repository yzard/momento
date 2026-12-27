"""Prepare explicit website/app trust files for an iOS build."""

import argparse
import json
import plistlib
import re
from pathlib import Path


def prepare(domain: str, app_id: str, entitlements: Path, association: Path) -> None:
    labels = domain.split(".")
    if len(labels) < 2 or any(
        not re.fullmatch(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?", label)
        for label in labels
    ) or len(domain) > 253:
        raise ValueError("AutoFill domain must be a lowercase DNS hostname, without a URL, port, path, or wildcard")
    if not re.fullmatch(r"[A-Z0-9]{10}\.[A-Za-z0-9.-]+", app_id):
        raise ValueError("AutoFill requires the signing team and application bundle identifier")
    entitlements.parent.mkdir(parents=True, exist_ok=True)
    entitlements.write_bytes(plistlib.dumps({
        "com.apple.developer.associated-domains": ["webcredentials:" + domain]
    }))
    association.parent.mkdir(parents=True, exist_ok=True)
    association.write_text(json.dumps({"webcredentials": {"apps": [app_id]}}, indent=2) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--domain", required=True)
    parser.add_argument("--app-id", required=True)
    parser.add_argument("--entitlements", required=True, type=Path)
    parser.add_argument("--association", required=True, type=Path)
    args = parser.parse_args()
    prepare(args.domain, args.app_id, args.entitlements, args.association)

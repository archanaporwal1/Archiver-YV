#!/usr/bin/env python3
"""
Keystore Base64 Encoder & GitHub Actions Injector for Archiver-YV.
Usage:
  Encode local .jks to Base64 for GitHub Secret KEYSTORE_BASE64:
    python3 scripts/inject_keystore.py --encode path/to/my-upload-key.jks

  Decode KEYSTORE_BASE64 env var in CI:
    KEYSTORE_BASE64=... python3 scripts/inject_keystore.py --decode --out my-upload-key.jks
"""

import argparse
import base64
import os
import sys


def encode_keystore(path: str) -> None:
    if not os.path.isfile(path):
        print(f"Error: Keystore not found at {path}", file=sys.stderr)
        sys.exit(1)
    with open(path, "rb") as f:
        encoded = base64.b64encode(f.read()).decode("ascii")
    print(encoded)


def decode_keystore(out_path: str) -> None:
    b64_data = os.environ.get("KEYSTORE_BASE64", "").strip()
    if not b64_data:
        print("Error: KEYSTORE_BASE64 environment variable is empty or unset.", file=sys.stderr)
        sys.exit(1)
    raw = base64.b64decode(b64_data)
    with open(out_path, "wb") as f:
        f.write(raw)
    os.chmod(out_path, 0o600)
    print(f"Injected keystore ({len(raw)} bytes) -> {out_path}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Archiver-YV Keystore Base64 Injector")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--encode", metavar="JKS_PATH", help="Encode a .jks file to Base64")
    group.add_argument("--decode", action="store_true", help="Decode KEYSTORE_BASE64 env var to file")
    parser.add_argument("--out", default="my-upload-key.jks", help="Output keystore path for --decode")
    args = parser.parse_args()

    if args.encode:
        encode_keystore(args.encode)
    elif args.decode:
        decode_keystore(args.out)


if __name__ == "__main__":
    main()

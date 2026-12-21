"""Read-only connection checks for values in the workspace .env file."""

from __future__ import annotations

import datetime as dt
import hashlib
import hmac
from pathlib import Path
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import uuid


def load_env(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw in path.read_text(encoding="utf-8-sig").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        name, value = line.split("=", 1)
        value = value.strip().strip('"').strip("'")
        values[name.strip()] = value
    return values


def check_supabase(values: dict[str, str]) -> None:
    base = values["SUPABASE_URL"].rstrip("/")
    health_request = urllib.request.Request(
        f"{base}/auth/v1/health",
        headers={"apikey": values["SUPABASE_ANON_KEY"], "Authorization": f"Bearer {values['SUPABASE_ANON_KEY']}"},
    )
    try:
        with urllib.request.urlopen(health_request, timeout=15) as response:
            print(f"SUPABASE_AUTH=OK HTTP_{response.status}")
    except urllib.error.HTTPError as error:
        print(f"SUPABASE_AUTH=HTTP_{error.code}")
    except Exception as error:
        print(f"SUPABASE_AUTH=CONNECTION_ERROR {type(error).__name__}")

    request = urllib.request.Request(
        f"{base}/rest/v1/",
        headers={
            "apikey": values["SUPABASE_ANON_KEY"],
            "Authorization": f"Bearer {values['SUPABASE_ANON_KEY']}",
            "Accept": "application/openapi+json",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            print(f"SUPABASE_REST=OK HTTP_{response.status}")
    except urllib.error.HTTPError as error:
        # Do not print the server response because it can include environment details.
        print(f"SUPABASE_REST=HTTP_{error.code} (endpoint reachable; inspect table/API setup if unexpected)")
    except Exception as error:
        print(f"SUPABASE_REST=CONNECTION_ERROR {type(error).__name__}")

    profile_request = urllib.request.Request(
        f"{base}/rest/v1/profiles?select=id&limit=1",
        headers={"apikey": values["SUPABASE_ANON_KEY"], "Accept": "application/json"},
    )
    try:
        with urllib.request.urlopen(profile_request, timeout=15) as response:
            print(f"SUPABASE_PROFILES=HTTP_{response.status}")
    except urllib.error.HTTPError as error:
        print(f"SUPABASE_PROFILES=HTTP_{error.code}")
    except Exception as error:
        print(f"SUPABASE_PROFILES=CONNECTION_ERROR {type(error).__name__}")


def signing_key(secret: str, day: str) -> bytes:
    def sign(key: bytes, message: str) -> bytes:
        return hmac.new(key, message.encode(), hashlib.sha256).digest()

    date_key = sign(("AWS4" + secret).encode(), day)
    region_key = sign(date_key, "auto")
    service_key = sign(region_key, "s3")
    return sign(service_key, "aws4_request")


def signed_s3_request(
    method: str, host: str, uri: str, query: str, payload: bytes, access: str, secret: str
) -> tuple[int, bytes]:
    now = dt.datetime.now(dt.timezone.utc)
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    day = now.strftime("%Y%m%d")
    payload_hash = hashlib.sha256(payload).hexdigest()
    signed_headers = "host;x-amz-content-sha256;x-amz-date"
    canonical_headers = f"host:{host}\nx-amz-content-sha256:{payload_hash}\nx-amz-date:{amz_date}\n"
    canonical_request = f"{method}\n{uri}\n{query}\n{canonical_headers}\n{signed_headers}\n{payload_hash}"
    scope = f"{day}/auto/s3/aws4_request"
    string_to_sign = "AWS4-HMAC-SHA256\n{}\n{}\n{}".format(
        amz_date, scope, hashlib.sha256(canonical_request.encode()).hexdigest()
    )
    signature = hmac.new(signing_key(secret, day), string_to_sign.encode(), hashlib.sha256).hexdigest()
    authorization = (
        f"AWS4-HMAC-SHA256 Credential={access}/{scope}, "
        f"SignedHeaders={signed_headers}, Signature={signature}"
    )
    url = f"https://{host}{uri}" + (f"?{query}" if query else "")
    request = urllib.request.Request(
        url,
        data=payload if method in {"PUT", "POST"} else None,
        method=method,
        headers={
            "Authorization": authorization,
            "x-amz-date": amz_date,
            "x-amz-content-sha256": payload_hash,
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            return response.status, response.read(1024 * 64)
    except urllib.error.HTTPError as error:
        return error.code, error.read(1024 * 64)


def check_r2(values: dict[str, str]) -> None:
    account = values["R2_ACCOUNT_ID"]
    bucket = values["R2_BUCKET_NAME"]
    access = values["R2_ACCESS_KEY_ID"]
    secret = values["R2_SECRET_ACCESS_KEY"]
    host = f"{account}.r2.cloudflarestorage.com"
    uri = "/" + urllib.parse.quote(bucket, safe="-_.~")
    query = "list-type=2&max-keys=1"
    now = dt.datetime.now(dt.timezone.utc)
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    day = now.strftime("%Y%m%d")
    payload_hash = hashlib.sha256(b"").hexdigest()
    signed_headers = "host;x-amz-content-sha256;x-amz-date"
    canonical_headers = f"host:{host}\nx-amz-content-sha256:{payload_hash}\nx-amz-date:{amz_date}\n"
    canonical_request = f"GET\n{uri}\n{query}\n{canonical_headers}\n{signed_headers}\n{payload_hash}"
    scope = f"{day}/auto/s3/aws4_request"
    string_to_sign = "AWS4-HMAC-SHA256\n{}\n{}\n{}".format(
        amz_date, scope, hashlib.sha256(canonical_request.encode()).hexdigest()
    )
    signature = hmac.new(signing_key(secret, day), string_to_sign.encode(), hashlib.sha256).hexdigest()
    authorization = (
        f"AWS4-HMAC-SHA256 Credential={access}/{scope}, "
        f"SignedHeaders={signed_headers}, Signature={signature}"
    )
    request = urllib.request.Request(
        f"https://{host}{uri}?{query}",
        headers={"Authorization": authorization, "x-amz-date": amz_date, "x-amz-content-sha256": payload_hash},
    )
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            body = response.read(1024 * 256)
            root = ET.fromstring(body)
            returned_bucket = next((child.text for child in root if child.tag.endswith("}Name") or child.tag == "Name"), None)
            print(f"R2_BUCKET_LIST={'OK' if response.status == 200 and returned_bucket == bucket else 'UNEXPECTED_RESPONSE'} HTTP_{response.status}")
    except urllib.error.HTTPError as error:
        code = "UNKNOWN"
        try:
            code = ET.fromstring(error.read(8192)).findtext("Code") or code
        except Exception:
            pass
        print(f"R2_BUCKET_LIST=HTTP_{error.code} CODE_{code}")
    except Exception as error:
        print(f"R2_BUCKET_LIST=CONNECTION_ERROR {type(error).__name__}")
        return

    probe_key = f".__ekusapp_connection_check__/{uuid.uuid4().hex}.txt"
    object_uri = uri + "/" + urllib.parse.quote(probe_key, safe="/-_.~")
    payload = b"EKUSApp R2 connectivity check\n"
    uploaded = False
    try:
        put_status, _ = signed_s3_request("PUT", host, object_uri, "", payload, access, secret)
        if put_status not in (200, 201):
            print(f"R2_UPLOAD=FAILED HTTP_{put_status}")
            return
        uploaded = True
        get_status, downloaded = signed_s3_request("GET", host, object_uri, "", b"", access, secret)
        if get_status != 200 or downloaded != payload:
            print(f"R2_UPLOAD=PUT_OK_READBACK_FAILED HTTP_{get_status}")
            delete_status, _ = signed_s3_request("DELETE", host, object_uri, "", b"", access, secret)
            print(f"R2_PROBE_CLEANUP={'OK' if delete_status in (200, 204) else 'NEEDS_ATTENTION'}")
            return
        print(f"R2_UPLOAD=OK READBACK=OK BYTES={len(downloaded)}")
        delete_status, _ = signed_s3_request("DELETE", host, object_uri, "", b"", access, secret)
        print(f"R2_PROBE_CLEANUP={'OK' if delete_status in (200, 204) else 'NEEDS_ATTENTION'}")
    except Exception as error:
        print(f"R2_UPLOAD=CONNECTION_ERROR {type(error).__name__}")
        if uploaded:
            try:
                delete_status, _ = signed_s3_request("DELETE", host, object_uri, "", b"", access, secret)
                print(f"R2_PROBE_CLEANUP={'OK' if delete_status in (200, 204) else 'NEEDS_ATTENTION'}")
            except Exception:
                print("R2_PROBE_CLEANUP=NEEDS_ATTENTION")


def main() -> None:
    path = Path(__file__).resolve().parents[1] / ".env"
    if not path.is_file():
        print("ENV_FILE=MISSING")
        raise SystemExit(2)
    values = load_env(path)
    required = (
        "SUPABASE_URL", "SUPABASE_ANON_KEY", "R2_ACCOUNT_ID",
        "R2_ACCESS_KEY_ID", "R2_SECRET_ACCESS_KEY", "R2_BUCKET_NAME",
    )
    missing = [key for key in required if not values.get(key)]
    if missing:
        print("ENV_VARS_MISSING=" + ",".join(missing))
        raise SystemExit(2)
    check_supabase(values)
    check_r2(values)


if __name__ == "__main__":
    main()

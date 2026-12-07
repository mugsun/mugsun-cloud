#!/usr/bin/env python3
"""单体版（mugsun-boot）与微服务版（mugsun-cloud）同请求响应一致性对拍脚本。

向两个运行中的后端发送同一组接口请求，逐项比较 HTTP 状态码、统一返回体 code 与 JSON 数据结构键集合；
用于验证拆服务后对外契约与单体版保持一致。

用法：
    python3 scripts/boot_cloud_parity.py \
        --boot http://127.0.0.1:8080 \
        --cloud http://127.0.0.1:8188/api \
        [--boot-token <令牌>] [--cloud-token <令牌>]
"""
import argparse
import json
import sys
import urllib.error
import urllib.request

# 覆盖各核心与拆分服务的代表性读接口（无状态副作用）
PUBLIC_PROBES = [
    ("GET", "/ping"),
    ("GET", "/auth/captcha"),
]

AUTH_PROBES = [
    ("GET", "/auth/info"),
    ("GET", "/system/menu/routes"),
    ("GET", "/system/user/page?pageNum=1&pageSize=5"),
    ("GET", "/system/role/list"),
    ("GET", "/system/dept/tree"),
    ("GET", "/system/notice/page?pageNum=1&pageSize=5"),
    ("GET", "/system/workbench/overview"),
    ("GET", "/system/oper-log/page?pageNum=1&pageSize=5"),
    ("GET", "/system/login-log/page?pageNum=1&pageSize=5"),
    ("GET", "/system/report/list"),
    ("GET", "/system/gen-datasource/list"),
    ("GET", "/system/job/list"),
    ("GET", "/system/file/page?pageNum=1&pageSize=5"),
    ("GET", "/system/flow/definitions"),
    ("GET", "/system/gis/layers"),
    ("GET", "/system/track/apps"),
    ("GET", "/system/ai/models"),
]


def request_json(base_url: str, method: str, path: str, token: str | None):
    url = base_url.rstrip("/") + path
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = token
    req = urllib.request.Request(url, method=method, headers=headers)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(req, timeout=10) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return resp.status, parse_json(raw)
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8", errors="replace")
        return err.code, parse_json(raw)


def parse_json(text: str):
    try:
        return json.loads(text)
    except Exception:
        return text


def shape(value):
    if isinstance(value, dict):
        return {k: shape(v) for k, v in sorted(value.items())}
    if isinstance(value, list):
        return [shape(value[0])] if value else []
    if value is None:
        return "null"
    return type(value).__name__


def compare_one(boot_url, cloud_url, method, path, boot_token, cloud_token):
    b_status, b_body = request_json(boot_url, method, path, boot_token)
    c_status, c_body = request_json(cloud_url, method, path, cloud_token)
    diffs = []
    if b_status != c_status:
        diffs.append(f"HTTP 状态不同：boot={b_status} cloud={c_status}")
    if isinstance(b_body, dict) and isinstance(c_body, dict):
        if b_body.get("code") != c_body.get("code"):
            diffs.append(f"返回 code 不同：boot={b_body.get('code')} cloud={c_body.get('code')}")
        b_keys = sorted(b_body.keys())
        c_keys = sorted(c_body.keys())
        if b_keys != c_keys:
            diffs.append(f"顶层字段不同：boot={b_keys} cloud={c_keys}")
        b_data = b_body.get("data")
        c_data = c_body.get("data")
        if isinstance(b_data, dict) and isinstance(c_data, dict):
            if sorted(b_data.keys()) != sorted(c_data.keys()):
                diffs.append(f"data 键不同：boot={sorted(b_data.keys())} cloud={sorted(c_data.keys())}")
    elif type(b_body) is not type(c_body):
        diffs.append(f"返回类型不同：boot={type(b_body).__name__} cloud={type(c_body).__name__}")
    return b_status, c_status, diffs


def main() -> int:
    parser = argparse.ArgumentParser(description="单体版与微服务版接口响应一致性对拍")
    parser.add_argument("--boot", required=True, help="单体版基地址，如 http://127.0.0.1:8080")
    parser.add_argument("--cloud", required=True, help="微服务版入口地址，如 http://127.0.0.1:8080")
    parser.add_argument("--boot-token", default=None, help="单体版登录令牌（可选，不传则只测公开与 401 拦截）")
    parser.add_argument("--cloud-token", default=None, help="微服务版登录令牌")
    args = parser.parse_args()

    probes = list(PUBLIC_PROBES) + list(AUTH_PROBES)
    failed = 0
    for method, path in probes:
        b_st, c_st, diffs = compare_one(args.boot, args.cloud, method, path, args.boot_token, args.cloud_token)
        if diffs:
            failed += 1
            print(f"DIFF {method} {path} -> {'; '.join(diffs)}")
        else:
            print(f"OK   {method} {path} (boot={b_st}, cloud={c_st})")
    print(f"共对拍 {len(probes)} 个接口，一致 {len(probes) - failed}，差异 {failed}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())

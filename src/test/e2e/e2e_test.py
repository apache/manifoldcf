#!/usr/bin/env python3
# Licensed to the Apache Software Foundation (ASF) under one or more
# contributor license agreements.  See the NOTICE file distributed with
# this work for additional information regarding copyright ownership.
# The ASF licenses this file to You under the Apache License, Version 2.0
# (the "License"); you may not use this file except in compliance with
# the License.  You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""End-to-end test runner for Apache ManifoldCF (Legacy Jetty & Spring Boot).

Validates live local examples (dist/example, dist/example-spring-boot) and
Docker images (Dockerfile, Dockerfile.spring-boot) over HTTP using only the
Python standard library.
"""

import argparse
import base64
import http.cookiejar
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request


def make_basic_auth(user="admin", password="admin"):
    token = base64.b64encode(f"{user}:{password}".encode("utf-8")).decode("ascii")
    return f"Basic {token}"


def http_req(opener, method, url, data=None, headers=None, timeout=15):
    hdrs = dict(headers or {})
    body = None
    if data is not None:
        if isinstance(data, (dict, list)):
            body = json.dumps(data).encode("utf-8")
            hdrs.setdefault("Content-Type", "application/json")
        elif isinstance(data, str):
            body = data.encode("utf-8")
        else:
            body = data
    req = urllib.request.Request(url, data=body, headers=hdrs, method=method)
    try:
        with opener.open(req, timeout=timeout) as resp:
            return resp.status, dict(resp.headers), resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read().decode("utf-8", errors="replace")


def wait_for_ready(opener, url, check_fn, timeout_sec=120):
    deadline = time.time() + timeout_sec
    last_err = None
    while time.time() < deadline:
        try:
            code, hdrs, body = http_req(opener, "GET", url, timeout=5)
            if check_fn(code, body):
                return code, body
            last_err = f"HTTP {code}: {body[:200]}"
        except Exception as e:
            last_err = str(e)
        time.sleep(2)
    raise RuntimeError(f"Timed out waiting for {url}: {last_err}")


def assert_true(cond, msg):
    if not cond:
        raise AssertionError(msg)
    print(f"  [PASS] {msg}")


def extract_mcf_fields(obj):
    """Flatten both standard JSON dicts and ManifoldCF _children_ dicts."""
    if not isinstance(obj, dict):
        return {}
    out = dict(obj)
    children = obj.get("_children_")
    if isinstance(children, list):
        for child in children:
            if isinstance(child, dict) and "_type_" in child:
                out[child["_type_"]] = child.get("_value_")
    return out


def test_crawler_ui_login(base_url, prefix="/mcf-crawler-ui"):
    cj = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
    code, _, body = http_req(opener, "GET", f"{base_url}{prefix}/login.jsp")
    assert_true(
        code == 200 and "ManifoldCF" in body,
        f"Legacy Crawler-UI login page reachable at {prefix}/login.jsp (HTTP {code})",
    )
    form = urllib.parse.urlencode({"userID": "admin", "password": "admin"}).encode("utf-8")
    code, _, body = http_req(
        opener,
        "POST",
        f"{base_url}{prefix}/setupAdminProfile.jsp",
        data=form,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
    )
    assert_true(code == 200, f"Legacy Crawler-UI login POST succeeded (HTTP {code})")
    code, _, body = http_req(opener, "GET", f"{base_url}{prefix}/index.jsp")
    assert_true(
        code == 200 and ("Welcome to Apache ManifoldCF" in body or "Navigation" in body or "showjobstatus.jsp" in body),
        f"Legacy Crawler-UI authenticated index page rendered (HTTP {code})",
    )


def test_authority_service(base_url):
    opener = urllib.request.build_opener()
    code, _, body = http_req(opener, "GET", f"{base_url}/mcf-authority-service/UserACLs?username=testuser")
    assert_true(code == 200, f"Authority Service /mcf-authority-service/UserACLs responded HTTP {code}")


def test_rest_v1_crawl(base_url, crawl_dir, do_crawl=True):
    cj = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))

    code, _, body = http_req(
        opener, "POST", f"{base_url}/mcf-api-service/json/LOGIN", data={"userID": "admin", "password": "admin"}
    )
    assert_true(code in (200, 201), f"REST API v1 /json/LOGIN succeeded (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/mcf-api-service/json/repositoryconnectors")
    assert_true(code == 200, f"REST API v1 /json/repositoryconnectors returned HTTP {code}")
    assert_true("SharePointRepository" not in body, "SharePointRepository is NOT registered")
    assert_true("FileConnector" in body, "FileConnector is registered in REST API v1")

    if not do_crawl:
        return

    out_name = "e2e-v1-null-out"
    repo_name = "e2e-v1-fs-repo"
    job_id = None
    try:
        out_payload = {
            "outputconnection": {
                "name": out_name,
                "description": "E2E Null Output",
                "class_name": "org.apache.manifoldcf.agents.output.nullconnector.NullConnector",
                "max_connections": 10,
                "isnew": True,
            }
        }
        code, _, body = http_req(
            opener, "PUT", f"{base_url}/mcf-api-service/json/outputconnections/{out_name}", data=out_payload
        )
        assert_true(code in (200, 201), f"REST v1 created Null Output connection '{out_name}' (HTTP {code})")

        repo_payload = {
            "repositoryconnection": {
                "name": repo_name,
                "description": "E2E File System Repo",
                "class_name": "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector",
                "max_connections": 10,
                "isnew": True,
            }
        }
        code, _, body = http_req(
            opener, "PUT", f"{base_url}/mcf-api-service/json/repositoryconnections/{repo_name}", data=repo_payload
        )
        assert_true(code in (200, 201), f"REST v1 created FileSystem Repository connection '{repo_name}' (HTTP {code})")

        job_payload = {
            "job": {
                "description": "E2E V1 Crawl Job",
                "repository_connection": repo_name,
                "pipelinestage": [
                    {
                        "stage_id": "0",
                        "stage_isoutput": "true",
                        "stage_connectionname": out_name,
                    }
                ],
                "document_specification": {
                    "startpoint": {
                        "_attribute_path": crawl_dir,
                        "include": {"_attribute_type": "file", "_attribute_match": "*"},
                    }
                },
                "start_mode": "manual",
                "run_mode": "scan once",
                "hopcount_mode": "accurate",
                "recrawl_interval": "86400000",
                "max_recrawl_interval": "infinite",
                "expiration_interval": "infinite",
                "reseed_interval": "3600000",
                "priority": "5",
            }
        }
        code, _, body = http_req(opener, "POST", f"{base_url}/mcf-api-service/json/jobs", data=job_payload)
        assert_true(code in (200, 201), f"REST v1 created crawl job (HTTP {code})")
        job_id = json.loads(body)["job_id"]

        code, _, body = http_req(opener, "PUT", f"{base_url}/mcf-api-service/json/start/{job_id}", data={})
        assert_true(code in (200, 201), f"REST v1 started crawl job {job_id} (HTTP {code})")

        deadline = time.time() + 90
        final_status = None
        last_body = ""
        while time.time() < deadline:
            code, _, body = http_req(opener, "GET", f"{base_url}/mcf-api-service/json/jobstatuses/{job_id}")
            last_body = body
            raw = json.loads(body).get("jobstatus", {})
            if isinstance(raw, list):
                raw = raw[0] if raw else {}
            st = extract_mcf_fields(raw)
            status_val = st.get("status", "")
            if status_val == "done":
                final_status = st
                break
            if status_val == "error":
                raise AssertionError(f"Job {job_id} ended in error: {st}")
            time.sleep(2)
        assert_true(final_status is not None, f"REST v1 crawl job {job_id} completed with status=done (last={last_body[:250]})")
        processed = int(final_status.get("documents_processed", 0))
        assert_true(processed >= 1, f"REST v1 crawl processed {processed} document(s) from {crawl_dir}")
    finally:
        if job_id:
            http_req(opener, "DELETE", f"{base_url}/mcf-api-service/json/jobs/{job_id}")
            for _ in range(30):
                c, _, _ = http_req(opener, "GET", f"{base_url}/mcf-api-service/json/jobs/{job_id}")
                if c == 404:
                    break
                time.sleep(1)
        http_req(opener, "DELETE", f"{base_url}/mcf-api-service/json/repositoryconnections/{repo_name}")
        http_req(opener, "DELETE", f"{base_url}/mcf-api-service/json/outputconnections/{out_name}")


def test_spring_boot_features_and_v2_crawl(base_url, crawl_dir):
    opener = urllib.request.build_opener()
    auth = {"Authorization": make_basic_auth("admin", "admin")}

    code, _, body = http_req(opener, "GET", f"{base_url}/actuator/health")
    assert_true(code == 200 and '"UP"' in body, f"Spring Boot /actuator/health is UP (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/health")
    assert_true(code == 200 and '"UP"' in body, f"REST API v2 /api/v2/health is UP (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/ui/")
    assert_true(code == 200 and "ManifoldCF" in body, f"Modern Admin Console UI /ui/ served (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/openapi", headers=auth)
    assert_true(code == 200 and '"openapi"' in body, f"OpenAPI 3.x spec /api/v2/openapi valid (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/mcf-api-service/swagger-ui", headers=auth)
    assert_true(code == 200, f"Swagger UI /mcf-api-service/swagger-ui reachable (HTTP {code})")

    code, _, _ = http_req(opener, "GET", f"{base_url}/api/v2/repository-connections")
    assert_true(code == 401, f"Unauthenticated /api/v2/repository-connections properly rejected (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/auth/me", headers=auth)
    assert_true(code == 200 and "admin" in body, f"REST API v2 /api/v2/auth/me authenticated admin (HTTP {code})")

    code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/connectors/repository", headers=auth)
    assert_true(code == 200, f"REST API v2 /api/v2/connectors/repository returned HTTP {code}")
    assert_true("SharePointRepository" not in body, "SharePointRepository is NOT registered in API v2")
    assert_true("FileConnector" in body, "FileConnector is registered in API v2")

    out_name = "e2e-v2-null-out"
    repo_name = "e2e-v2-fs-repo"
    job_id = None
    try:
        out_payload = {
            "name": out_name,
            "description": "E2E V2 Null Output",
            "class_name": "org.apache.manifoldcf.agents.output.nullconnector.NullConnector",
            "max_connections": 10,
            "isnew": True,
        }
        code, _, body = http_req(
            opener, "POST", f"{base_url}/api/v2/output-connections", data=out_payload, headers=auth
        )
        assert_true(code in (200, 201), f"REST v2 created Null Output connection '{out_name}' (HTTP {code})")

        repo_payload = {
            "name": repo_name,
            "description": "E2E V2 File System Repo",
            "class_name": "org.apache.manifoldcf.crawler.connectors.filesystem.FileConnector",
            "max_connections": 10,
            "isnew": True,
        }
        code, _, body = http_req(
            opener, "POST", f"{base_url}/api/v2/repository-connections", data=repo_payload, headers=auth
        )
        assert_true(code in (200, 201), f"REST v2 created FileSystem Repository connection '{repo_name}' (HTTP {code})")

        code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/config/export", headers=auth)
        assert_true(
            code == 200 and out_name in body and repo_name in body,
            f"GitOps /api/v2/config/export contains created connections (HTTP {code})",
        )

        job_payload = {
            "description": "E2E V2 Crawl Job",
            "repository_connection": repo_name,
            "pipelinestage": [
                {
                    "stage_id": "0",
                    "stage_isoutput": "true",
                    "stage_connectionname": out_name,
                }
            ],
            "document_specification": {
                "startpoint": {
                    "_attribute_path": crawl_dir,
                    "include": {"_attribute_type": "file", "_attribute_match": "*"},
                }
            },
            "start_mode": "manual",
            "run_mode": "scan once",
            "hopcount_mode": "accurate",
            "recrawl_interval": "86400000",
            "max_recrawl_interval": "infinite",
            "expiration_interval": "infinite",
            "reseed_interval": "3600000",
            "priority": "5",
        }
        code, _, body = http_req(opener, "POST", f"{base_url}/api/v2/jobs", data=job_payload, headers=auth)
        assert_true(code in (200, 201), f"REST v2 created crawl job (HTTP {code})")
        parsed = json.loads(body)
        job_id = str(parsed.get("id") or parsed.get("job_id"))

        code, _, body = http_req(opener, "POST", f"{base_url}/api/v2/jobs/{job_id}/start", headers=auth)
        assert_true(code in (200, 202, 204), f"REST v2 started crawl job {job_id} (HTTP {code})")

        deadline = time.time() + 90
        final_status = None
        last_body = ""
        while time.time() < deadline:
            code, _, body = http_req(opener, "GET", f"{base_url}/api/v2/jobs/{job_id}/status", headers=auth)
            last_body = body
            raw = json.loads(body)
            if "jobstatus" in raw:
                raw = raw["jobstatus"]
            st = extract_mcf_fields(raw)
            status_val = st.get("status", "")
            if status_val == "done":
                final_status = st
                break
            if status_val == "error":
                raise AssertionError(f"Job {job_id} ended in error: {st}")
            time.sleep(2)
        assert_true(final_status is not None, f"REST v2 crawl job {job_id} completed with status=done (last={last_body[:250]})")
        processed = int(final_status.get("documents_processed", 0))
        assert_true(processed >= 1, f"REST v2 crawl processed {processed} document(s) from {crawl_dir}")
    finally:
        if job_id:
            http_req(opener, "DELETE", f"{base_url}/api/v2/jobs/{job_id}", headers=auth)
            for _ in range(30):
                c, _, _ = http_req(opener, "GET", f"{base_url}/api/v2/jobs/{job_id}", headers=auth)
                if c == 404:
                    break
                time.sleep(1)
        http_req(opener, "DELETE", f"{base_url}/api/v2/repository-connections/{repo_name}", headers=auth)
        http_req(opener, "DELETE", f"{base_url}/api/v2/output-connections/{out_name}", headers=auth)


def main():
    parser = argparse.ArgumentParser(description="Apache ManifoldCF end-to-end test runner")
    parser.add_argument("--mode", choices=["legacy", "spring-boot"], required=True)
    parser.add_argument("--base-url", default="http://localhost:8345")
    parser.add_argument("--crawl-dir", required=True)
    args = parser.parse_args()

    opener = urllib.request.build_opener()
    print(f"=== Running E2E suite ({args.mode}) against {args.base_url} (crawl_dir={args.crawl_dir}) ===")

    if args.mode == "legacy":
        wait_for_ready(opener, f"{args.base_url}/mcf-crawler-ui/login.jsp", lambda c, b: c == 200)
        test_crawler_ui_login(args.base_url, prefix="/mcf-crawler-ui")
        test_authority_service(args.base_url)
        test_rest_v1_crawl(args.base_url, args.crawl_dir, do_crawl=True)
    else:
        wait_for_ready(opener, f"{args.base_url}/actuator/health", lambda c, b: c == 200 and '"UP"' in b)
        test_spring_boot_features_and_v2_crawl(args.base_url, args.crawl_dir)
        test_crawler_ui_login(args.base_url, prefix="")
        test_authority_service(args.base_url)
        test_rest_v1_crawl(args.base_url, args.crawl_dir, do_crawl=False)

    print(f"=== ALL E2E TESTS PASSED ({args.mode}) ===")


if __name__ == "__main__":
    main()

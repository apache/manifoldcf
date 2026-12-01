<!--
 Licensed to the Apache Software Foundation (ASF) under one or more
 contributor license agreements.  See the NOTICE file distributed with
 this work for additional information regarding copyright ownership.
 The ASF licenses this file to You under the Apache License, Version 2.0
 (the "License"); you may not use this file except in compliance with
 the License.  You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License.
-->

# End-to-End Distribution & Docker Tests

`e2e_test.py` runs black-box end-to-end verification against live Apache ManifoldCF instances (local `dist/` examples or Docker containers) using only the Python 3 standard library.

## Usage

Prepare a sample directory to crawl:

```bash
mkdir -p /tmp/mcf-e2e-docs
echo "sample document" > /tmp/mcf-e2e-docs/doc1.txt
```

### Legacy Jetty (`dist/example` or `Dockerfile`)

```bash
python3 src/test/e2e/e2e_test.py \
  --mode legacy \
  --base-url http://localhost:8345 \
  --crawl-dir /tmp/mcf-e2e-docs
```

### Spring Boot (`dist/example-spring-boot` or `Dockerfile.spring-boot`)

```bash
python3 src/test/e2e/e2e_test.py \
  --mode spring-boot \
  --base-url http://localhost:8345 \
  --crawl-dir /tmp/mcf-e2e-docs
```

When testing Docker containers, mount the crawl directory into the container with `-v /tmp/mcf-e2e-docs:/tmp/mcf-e2e-docs:ro`.

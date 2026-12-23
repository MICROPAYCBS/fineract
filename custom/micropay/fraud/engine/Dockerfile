#
# Copyright (c) 2026 Micropay. All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
# proprietary software and is not licensed under the Apache License.
# No part of it may be copied, modified, distributed, sublicensed or
# used without the prior written permission of Micropay. See the
# LICENSE file in the root of this repository.
#
# Fraud engine image. Build the jar first, then the image, from the Fineract repository root:
#
#   ./gradlew :custom:micropay:fraud:engine:bootJar -x test
#   docker build -t micropay-fraud-engine:latest custom/micropay/fraud/engine
#
# All settings are FRAUD_* environment variables (see ../README.md, "Settings"); none are built in.

FROM azul/zulu-openjdk-alpine:25-jre
WORKDIR /app
# .dockerignore leaves only the executable jar in build/libs (not -plain, -sources or -javadoc).
COPY build/libs/micropay-fraud-engine-*.jar /app/engine.jar
USER nobody:nogroup
EXPOSE 8090
ENV JAVA_OPTS="-Xmx512m"
# The engine has no health endpoint of its own; an open port means it has started.
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD nc -z 127.0.0.1 8090 || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Duser.timezone=UTC -jar /app/engine.jar"]

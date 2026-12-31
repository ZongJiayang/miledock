FROM node:24-alpine
COPY worker.mjs /opt/miledock/worker.mjs
USER 10001:10001
ENTRYPOINT ["/bin/busybox", "timeout", "-s", "KILL", "3", "node", "--max-old-space-size=64", "/opt/miledock/worker.mjs"]

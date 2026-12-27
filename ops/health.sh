#!/bin/sh
set -eu
wget -T 4 -qO- "http://${SERVER_ADDRESS:-127.0.0.1}:${SERVER_PORT:-8080}/actuator/health" | grep -q '"UP"'

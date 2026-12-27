#!/bin/sh
set -eu
trivy image --scanners vuln --severity HIGH,CRITICAL --exit-code 1 smtp-service:local

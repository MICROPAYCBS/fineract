#!/usr/bin/env bash
#
# Copyright (c) 2026 Micropay. All rights reserved. Proprietary and confidential; see LICENSE.
#
# Nightly backup for the single-VPS setup: the three databases and Fineract's documents.
# Run from the folder that holds compose.yml, as the deploy user (a member of the docker group):
#   ./backup.sh                          # writes to /var/backups/micropay/<date>/
# Cron (02:30 every night, after the 02:00 Fineract jobs):
#   30 2 * * * cd /opt/micropay && ./backup.sh >> /var/log/micropay-backup.log 2>&1
#
# The files stay on this server for KEEP_DAYS days. Copy them to another place every night as well
# (see "Backups" in the guide): a backup on the same disk does not survive the loss of the server.

set -euo pipefail

BACKUP_ROOT="${BACKUP_ROOT:-/var/backups/micropay}"
KEEP_DAYS="${KEEP_DAYS:-14}"
stamp="$(date +%Y-%m-%d_%H%M)"
dir="${BACKUP_ROOT}/${stamp}"
umask 077
mkdir -p "${dir}"

dump() { # service user database
  docker compose exec -T "$1" pg_dump -U "$2" -d "$3" --format=custom --no-owner > "${dir}/$3.dump"
  echo "$(date -Is) ${3}: $(du -h "${dir}/$3.dump" | cut -f1)"
}

dump fineract-db fineract fineract_tenants
dump fineract-db fineract fineract_default
dump fraud-db fraud fraud_engine

# Uploaded documents and images
docker compose run --rm --no-deps -T -v "${dir}:/backup" --entrypoint tar fineract-files-init \
  -czf /backup/fineract-files.tar.gz -C /var/lib/fineract .
echo "$(date -Is) documents: $(du -h "${dir}/fineract-files.tar.gz" | cut -f1)"

# Check each dump can be read back
for f in "${dir}"/*.dump; do
  docker compose exec -T fineract-db pg_restore --list < "${f}" > /dev/null
done

find "${BACKUP_ROOT}" -mindepth 1 -maxdepth 1 -type d -mtime "+${KEEP_DAYS}" -exec rm -rf {} +
echo "$(date -Is) backup done: ${dir}"

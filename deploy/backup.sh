#!/bin/sh
# Copies the game database to a dated file, using SQLite's online backup, so the server can keep running.
# Keeps 14 days. Run nightly from cron as the rivalkeeps user (see DEPLOY.md).
set -e
DB=/opt/rivalkeeps/data/rivalkeeps.db
DEST=/opt/rivalkeeps/backups
mkdir -p "$DEST"
sqlite3 "$DB" ".backup '$DEST/rivalkeeps-$(date +%Y%m%d-%H%M).db'"
find "$DEST" -name 'rivalkeeps-*.db' -mtime +14 -delete

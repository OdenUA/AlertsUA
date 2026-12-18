#!/usr/bin/env bash
set -euo pipefail

echo "=== DEPLOY SCRIPT STARTED ==="

# ... original parameter parsing code ...

ARCHIVE_PATH=""
RELEASE_NAME=""
APP_USER="${APP_USER:-alerts-ua}"
APP_GROUP="${APP_GROUP:-alerts-ua}"
CURRENT_LINK="${CURRENT_LINK:-/srv/alerts-ua/app/current}"
RELEASES_DIR="${RELEASES_DIR:-/srv/alerts-ua/app/releases}"
# Выделенный рантайм проекта (правило безопасности №4: системный Node не трогаем;
# деплой не должен зависеть от его апгрейтов)
RUNTIME_NPM="${RUNTIME_NPM:-/srv/alerts-ua/runtime/node/bin/npm}"
API_SERVICE="${API_SERVICE:-alerts-ua-api.service}"
PUSH_SERVICE="${PUSH_SERVICE:-alerts-ua-push.service}"
# Воркеры-демоны (src/workers/daemon.ts): перезапускаются после деплоя,
# только если были активны (llm-worker.bat stop не должен отменяться деплоем).
WORKER_SERVICES="${WORKER_SERVICES:-alerts-ua-poll.service alerts-ua-telegram-ingest.service alerts-ua-telegram-parse.service}"
DTEK_SERVICE="${DTEK_SERVICE:-dtek-api.service}"
HEALTH_URL="${HEALTH_URL:-http://127.0.0.1:3100/api/v1/system/health}"
FORCE_NPM_INSTALL="${FORCE_NPM_INSTALL:-0}"

usage() {
  cat <<'EOF'
Usage: deploy_backend_release.sh --archive /tmp/backend-release.tgz [--release-name deploy-YYYYMMDD-HHMMSS]

Environment overrides:
  APP_USER           default: alerts-ua
  APP_GROUP          default: alerts-ua
  CURRENT_LINK       default: /srv/alerts-ua/app/current
  RELEASES_DIR       default: /srv/alerts-ua/app/releases
  RUNTIME_NPM        default: /srv/alerts-ua/runtime/node/bin/npm
  API_SERVICE        default: alerts-ua-api.service
  PUSH_SERVICE       default: alerts-ua-push.service
  WORKER_SERVICES    default: alerts-ua-poll.service alerts-ua-telegram-ingest.service alerts-ua-telegram-parse.service
  DTEK_SERVICE       default: dtek-api.service
  HEALTH_URL         default: http://127.0.0.1:3100/api/v1/system/health
  FORCE_NPM_INSTALL  default: 0
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --archive)
      ARCHIVE_PATH="$2"
      shift 2
      ;;
    --release-name)
      RELEASE_NAME="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1"
      usage
      exit 1
      ;;
  esac
done

echo "After parsing: ARCHIVE_PATH=$ARCHIVE_PATH"
echo "After parsing: RELEASE_NAME=$RELEASE_NAME"

if [[ -z "$ARCHIVE_PATH" ]]; then
  echo "--archive is required"
  usage
  exit 1
fi

if [[ ! -f "$ARCHIVE_PATH" ]]; then
  echo "Archive not found: $ARCHIVE_PATH"
  exit 1
fi

if [[ -z "$RELEASE_NAME" ]]; then
  RELEASE_NAME="deploy-$(date +%Y%m%d-%H%M%S)"
fi

if ! systemctl is-active --quiet "$DTEK_SERVICE"; then
  echo "Safety check failed: $DTEK_SERVICE is not active before deploy"
  exit 1
fi

PUSH_WAS_ACTIVE=0
if systemctl is-active --quiet "$PUSH_SERVICE"; then
  PUSH_WAS_ACTIVE=1
fi

ACTIVE_WORKERS=()
for worker in $WORKER_SERVICES; do
  # Только Type=simple: oneshot-юнит под таймером "active" лишь во время прогона.
  if systemctl is-active --quiet "$worker" \
    && [[ "$(systemctl show -p Type --value "$worker")" == "simple" ]]; then
    ACTIVE_WORKERS+=("$worker")
  fi
done

restart_workers() {
  local worker
  for worker in "${ACTIVE_WORKERS[@]}"; do
    systemctl restart "$worker" || return 1
  done
}

mkdir -p "$RELEASES_DIR"

PREVIOUS_RELEASE="$(readlink -f "$CURRENT_LINK" 2>/dev/null || true)"
NEW_RELEASE="$RELEASES_DIR/$RELEASE_NAME"

if [[ -e "$NEW_RELEASE" ]]; then
  echo "Release already exists: $NEW_RELEASE"
  exit 1
fi

PREVIOUS_PACKAGE_JSON_SUM=""
PREVIOUS_PACKAGE_LOCK_SUM=""

if [[ -n "$PREVIOUS_RELEASE" && -f "$PREVIOUS_RELEASE/package.json" ]]; then
  PREVIOUS_PACKAGE_JSON_SUM="$(sha256sum "$PREVIOUS_RELEASE/package.json" | awk '{print $1}')"
fi

if [[ -n "$PREVIOUS_RELEASE" && -f "$PREVIOUS_RELEASE/package-lock.json" ]]; then
  PREVIOUS_PACKAGE_LOCK_SUM="$(sha256sum "$PREVIOUS_RELEASE/package-lock.json" | awk '{print $1}')"
fi

cleanup() {
  rm -f "$ARCHIVE_PATH"
}

SYMLINK_FLIPPED=0

rollback() {
  if [[ -n "$PREVIOUS_RELEASE" ]]; then
    ln -sfn "$PREVIOUS_RELEASE" "$CURRENT_LINK"
    systemctl restart "$API_SERVICE"
    if [[ "$PUSH_WAS_ACTIVE" == "1" ]]; then
      systemctl restart "$PUSH_SERVICE"
    fi
    restart_workers || true
  fi
}

# Обрыв ssh-сессии после переключения симлинка раньше оставлял непроверенный
# релиз активным без отката (sshd шлёт SIGHUP скрипту). Теперь сигнал
# откатывает деплой, если симлинк уже переключён.
on_signal() {
  echo "Deploy interrupted by signal, rolling back"
  if [[ "$SYMLINK_FLIPPED" == "1" ]]; then
    rollback
  fi
  exit 1
}

check_health() {
  if command -v curl >/dev/null 2>&1; then
    curl --silent --fail "$HEALTH_URL" >/dev/null 2>&1
    return
  fi

  if command -v wget >/dev/null 2>&1; then
    wget -qO- "$HEALTH_URL" >/dev/null 2>&1
    return
  fi

  echo "Neither curl nor wget is available for health checks"
  return 1
}

trap cleanup EXIT
trap on_signal TERM INT HUP

install -d -o "$APP_USER" -g "$APP_GROUP" "$NEW_RELEASE"

if [[ -n "$PREVIOUS_RELEASE" ]]; then
  echo "Copying files from previous release: $PREVIOUS_RELEASE"
  cp -a "$CURRENT_LINK/." "$NEW_RELEASE/" || echo "Warning: copy failed, continuing anyway"
fi

echo "Removing old dist/scripts/sql/src"
rm -rf "$NEW_RELEASE/dist" "$NEW_RELEASE/scripts" "$NEW_RELEASE/sql" "$NEW_RELEASE/src" 2>/dev/null || true
rm -f \
  "$NEW_RELEASE/package.json" \
  "$NEW_RELEASE/package-lock.json" \
  "$NEW_RELEASE/nest-cli.json" \
  "$NEW_RELEASE/tsconfig.json" \
  "$NEW_RELEASE/tsconfig.build.json" 2>/dev/null || true

echo "Extracting archive: $ARCHIVE_PATH to $NEW_RELEASE"
tar -xzf "$ARCHIVE_PATH" -C "$NEW_RELEASE" || {
  echo "Error: tar extraction failed"
  exit 1
}
chown -R "$APP_USER:$APP_GROUP" "$NEW_RELEASE"

NEEDS_NPM_INSTALL="$FORCE_NPM_INSTALL"

if [[ ! -d "$NEW_RELEASE/node_modules" ]]; then
  NEEDS_NPM_INSTALL="1"
fi

if [[ "$NEEDS_NPM_INSTALL" != "1" ]]; then
  NEW_PACKAGE_JSON_SUM="$(sha256sum "$NEW_RELEASE/package.json" | awk '{print $1}')"
  NEW_PACKAGE_LOCK_SUM="$(sha256sum "$NEW_RELEASE/package-lock.json" | awk '{print $1}')"
  if [[ "$NEW_PACKAGE_JSON_SUM" != "$PREVIOUS_PACKAGE_JSON_SUM" || "$NEW_PACKAGE_LOCK_SUM" != "$PREVIOUS_PACKAGE_LOCK_SUM" ]]; then
    NEEDS_NPM_INSTALL="1"
  fi
fi

if [[ "$NEEDS_NPM_INSTALL" == "1" ]]; then
  if [[ ! -x "$RUNTIME_NPM" ]]; then
    echo "Runtime npm not found: $RUNTIME_NPM"
    exit 1
  fi

  rm -rf "$NEW_RELEASE/node_modules"
  if ! (
    cd "$NEW_RELEASE"
    runuser -u "$APP_USER" -- "$RUNTIME_NPM" ci --omit=dev
  ); then
    echo "Error: npm ci failed in $NEW_RELEASE; aborting deploy, previous release stays active"
    exit 1
  fi
fi

# Атомарная замена симлинка: ln -sfn — это unlink+symlink, между которыми
# current на микросекунду не существует.
ln -s "$NEW_RELEASE" "${CURRENT_LINK}.tmp"
mv -T "${CURRENT_LINK}.tmp" "$CURRENT_LINK"
SYMLINK_FLIPPED=1
systemctl restart "$API_SERVICE"

if ! systemctl is-active --quiet "$API_SERVICE"; then
  echo "API service failed to start after deploy, rolling back"
  rollback
  exit 1
fi

if [[ "$PUSH_WAS_ACTIVE" == "1" ]]; then
  if ! systemctl restart "$PUSH_SERVICE"; then
    echo "Push service failed to restart after deploy, rolling back"
    rollback
    exit 1
  fi

  if ! systemctl is-active --quiet "$PUSH_SERVICE"; then
    echo "Push service failed to start after deploy, rolling back"
    rollback
    exit 1
  fi
fi

if ! restart_workers; then
  echo "Worker daemon failed to restart after deploy, rolling back"
  rollback
  exit 1
fi

sleep 5

HEALTH_OK="0"
for _attempt in $(seq 1 15); do
  if check_health; then
    HEALTH_OK="1"
    break
  fi
  sleep 2
done

if [[ "$HEALTH_OK" != "1" ]]; then
  echo "Health check failed after deploy, rolling back"
  rollback
  exit 1
fi

if ! systemctl is-active --quiet "$DTEK_SERVICE"; then
  echo "Safety check failed: $DTEK_SERVICE is not active after deploy"
  rollback
  exit 1
fi

echo "release=$NEW_RELEASE"
echo "api=$(systemctl is-active "$API_SERVICE")"
echo "push=$(systemctl is-active "$PUSH_SERVICE")"
for worker in "${ACTIVE_WORKERS[@]}"; do
  echo "worker ${worker%.service}=$(systemctl is-active "$worker")"
done
echo "dtek=$(systemctl is-active "$DTEK_SERVICE")"
echo "health=ok"
echo "TEST_DEPLOY_SCRIPT_EXECUTED=$(date +%s)"
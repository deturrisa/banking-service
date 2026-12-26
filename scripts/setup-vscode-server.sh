#!/usr/bin/env bash
# setup-vscode-server.sh
# Installs code-server (VS Code in the browser) and configures optimal
# extensions + settings for a Kotlin + Spring Boot project.
#
# Usage:
#   chmod +x scripts/setup-vscode-server.sh
#   ./scripts/setup-vscode-server.sh
#
# Optional env vars:
#   CODE_SERVER_PORT   (default: 8080)
#   CODE_SERVER_PASSWORD  (if set, enables password auth)
#   INSTALL_DIR        (default: $HOME/.local)

set -euo pipefail

PORT="${CODE_SERVER_PORT:-8080}"
INSTALL_DIR="${INSTALL_DIR:-$HOME/.local}"
CODE_SERVER_BIN="${INSTALL_DIR}/bin/code-server"
USER_DATA_DIR="${HOME}/.local/share/code-server"
EXTENSIONS_DIR="${USER_DATA_DIR}/extensions"

echo "=== code-server setup for Kotlin / Spring Boot ==="

# ---------------------------------------------------------------------------
# 1. Install code-server if missing
# ---------------------------------------------------------------------------
if ! command -v code-server >/dev/null 2>&1 && [[ ! -x "${CODE_SERVER_BIN}" ]]; then
  echo "Installing code-server..."
  curl -fsSL https://code-server.dev/install.sh | sh -s -- --method=standalone --prefix="${INSTALL_DIR}"
  export PATH="${INSTALL_DIR}/bin:${PATH}"
else
  echo "code-server already available."
  export PATH="${INSTALL_DIR}/bin:${PATH}"
fi

CODE_SERVER="$(command -v code-server || echo "${CODE_SERVER_BIN}")"
echo "Using: ${CODE_SERVER}"
"${CODE_SERVER}" --version || true

# ---------------------------------------------------------------------------
# 2. Extensions optimised for Kotlin + Spring Boot + Gradle/Maven
# ---------------------------------------------------------------------------
# Official / widely used IDs (Open VSX / code-server compatible where possible)
EXTENSIONS=(
  # Kotlin language support
  "fwcd.kotlin"

  # Java language support (required by Kotlin + Spring tooling)
  "redhat.java"
  "vscjava.vscode-java-debug"
  "vscjava.vscode-java-test"
  "vscjava.vscode-java-dependency"
  "vscjava.vscode-java-pack"

  # Spring Boot
  "vmware.vscode-spring-boot"
  "vscjava.vscode-spring-boot-dashboard"
  "vscjava.vscode-spring-initializr"

  # Gradle / build
  "vscjava.vscode-gradle"

  # Editor quality of life
  "editorconfig.editorconfig"
  "streetsidesoftware.code-spell-checker"
  "eamodio.gitlens"
  "usernamehw.errorlens"
  "gruntfuggly.todo-tree"

  # YAML / properties / Docker (common in Spring projects)
  "redhat.vscode-yaml"
  "ms-azuretools.vscode-docker"
)

echo ""
echo "Installing extensions..."
for ext in "${EXTENSIONS[@]}"; do
  echo "  -> ${ext}"
  "${CODE_SERVER}" --install-extension "${ext}" --force 2>/dev/null \
    || echo "     (skipped or unavailable on this registry: ${ext})"
done

# ---------------------------------------------------------------------------
# 3. Workspace / user settings tuned for Kotlin Spring
# ---------------------------------------------------------------------------
SETTINGS_DIR="${USER_DATA_DIR}/User"
mkdir -p "${SETTINGS_DIR}"

cat > "${SETTINGS_DIR}/settings.json" << 'EOF'
{
  "java.configuration.updateBuildConfiguration": "automatic",
  "java.server.launchMode": "Standard",
  "java.jdt.ls.lombokSupport.enabled": true,
  "java.compile.nullAnalysis.mode": "automatic",
  "java.format.settings.url": "",
  "java.saveActions.organizeImports": true,

  "kotlin.languageServer.enabled": true,
  "kotlin.debugAdapter.enabled": true,

  "spring-boot.ls.checkJVM": true,
  "spring.initializr.defaultLanguage": "Kotlin",

  "files.exclude": {
    "**/.gradle": true,
    "**/build": true,
    "**/.idea": true,
    "**/*.iml": true
  },
  "files.watcherExclude": {
    "**/.gradle/**": true,
    "**/build/**": true,
    "**/.git/objects/**": true
  },

  "editor.formatOnSave": true,
  "editor.codeActionsOnSave": {
    "source.organizeImports": "explicit"
  },
  "editor.rulers": [120],
  "editor.tabSize": 4,
  "files.eol": "\n",

  "git.autofetch": true,
  "diffEditor.ignoreTrimWhitespace": false
}
EOF

echo "Wrote ${SETTINGS_DIR}/settings.json"

# ---------------------------------------------------------------------------
# 4. Recommended extensions list for the repo (optional .vscode)
# ---------------------------------------------------------------------------
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VSCODE_DIR="${REPO_ROOT}/.vscode"
mkdir -p "${VSCODE_DIR}"

cat > "${VSCODE_DIR}/extensions.json" << 'EOF'
{
  "recommendations": [
    "fwcd.kotlin",
    "redhat.java",
    "vscjava.vscode-java-pack",
    "vmware.vscode-spring-boot",
    "vscjava.vscode-spring-boot-dashboard",
    "vscjava.vscode-gradle",
    "editorconfig.editorconfig",
    "eamodio.gitlens"
  ]
}
EOF

echo "Wrote ${VSCODE_DIR}/extensions.json"

# ---------------------------------------------------------------------------
# 5. How to run
# ---------------------------------------------------------------------------
echo ""
echo "=== Setup complete ==="
echo "Start code-server with:"
echo ""
if [[ -n "${CODE_SERVER_PASSWORD:-}" ]]; then
  echo "  PASSWORD='${CODE_SERVER_PASSWORD}' ${CODE_SERVER} --bind-addr 0.0.0.0:${PORT} --auth password ."
else
  echo "  ${CODE_SERVER} --bind-addr 0.0.0.0:${PORT} --auth none ."
  echo ""
  echo "(Set CODE_SERVER_PASSWORD to enable password auth.)"
fi
echo ""
echo "Then open http://localhost:${PORT} (or your host/port mapping)."
echo "Open this repository folder in the UI for full Java/Kotlin LS support."

#!/usr/bin/env bash
set -euo pipefail
dest=dist/Nexo-Linux-x64
mkdir -p "$dest/bin"
cp desktop/build/Nexo "$dest/bin/Nexo"
cp desktop/PORTABLE.md "$dest/LEEME.md"
# Keep desktop integration and ABI compatibility with the host GTK stack.
# No installation of Nexo itself, Python, browser or service is required.
cat > "$dest/Nexo" <<'EOF'
#!/bin/sh
set -eu
HERE=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec "$HERE/bin/Nexo" "$@"
EOF
chmod +x "$dest/Nexo"

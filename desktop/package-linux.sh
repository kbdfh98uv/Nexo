#!/usr/bin/env bash
set -euo pipefail
dest=dist/Nexo-Linux-x64
mkdir -p "$dest/bin" "$dest/lib" "$dest/share"
cp desktop/build/Nexo "$dest/bin/Nexo"
cp desktop/PORTABLE.md "$dest/LEEME.md"
# Bundle link-time dependencies except the host libc/loader and low-level graphics drivers.
collect(){
  local target="$1" name file
  while read -r name file; do
    [[ -f "$file" ]] || continue
    case "$name" in
      libc.so.*|libm.so.*|libpthread.so.*|librt.so.*|libdl.so.*|libresolv.so.*|libutil.so.*|ld-linux*|libGL.so.*|libGLX.so.*|libEGL.so.*|libGLdispatch.so.*) continue ;;
    esac
    cp -L "$file" "$dest/lib/$name"
  done < <(ldd "$target" | awk '$2=="=>" && $3 ~ /^\// {print $1,$3}')
}
collect "$dest/bin/Nexo"
loader_dir=$(find /usr/lib -type d -path '*/gdk-pixbuf-2.0/2.10.0/loaders' -print -quit)
query=$(find /usr/lib -type f -name gdk-pixbuf-query-loaders -print -quit)
if [[ -n "$loader_dir" && -n "$query" ]]; then
  mkdir -p "$dest/lib/pixbuf-loaders"
  cp "$loader_dir"/*.so "$dest/lib/pixbuf-loaders/"
  cp "$query" "$dest/bin/"
  collect "$dest/bin/gdk-pixbuf-query-loaders"
  for plugin in "$dest/lib/pixbuf-loaders/"*.so; do collect "$plugin"; done
fi
for d in icons glib-2.0; do
  if [[ -d "/usr/share/$d" ]]; then cp -r "/usr/share/$d" "$dest/share/"; fi
done
# Keep license notices for the distributed packages.
mkdir -p "$dest/share/licenses"
while read -r pkg; do
  if [[ -f "/usr/share/doc/$pkg/copyright" ]]; then cp -L "/usr/share/doc/$pkg/copyright" "$dest/share/licenses/$pkg.txt"; fi
done < <(for lib in "$dest/lib/"*.so*; do dpkg-query -S "$(basename "$lib")" 2>/dev/null || true; done | sed 's/: \/.*//' | sort -u)
cat > "$dest/Nexo" <<'EOF'
#!/bin/sh
set -eu
HERE=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
export LD_LIBRARY_PATH="$HERE/lib"
export XDG_DATA_DIRS="$HERE/share:/usr/local/share:/usr/share"
if [ -x "$HERE/bin/gdk-pixbuf-query-loaders" ]; then
    export GDK_PIXBUF_MODULEDIR="$HERE/lib/pixbuf-loaders"
    CACHE=$(mktemp)
    trap 'rm -f "$CACHE"' EXIT
    "$HERE/bin/gdk-pixbuf-query-loaders" > "$CACHE"
    export GDK_PIXBUF_MODULE_FILE="$CACHE"
    "$HERE/bin/Nexo" "$@"
else
    exec "$HERE/bin/Nexo" "$@"
fi
EOF
chmod +x "$dest/Nexo"

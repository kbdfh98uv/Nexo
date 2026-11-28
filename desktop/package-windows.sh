#!/usr/bin/env bash
set -euo pipefail
dest=dist/Nexo-Windows-x64
mkdir -p "$dest/certs" "$dest/share"
cp desktop/build/Nexo.exe "$dest/"
# Recursively collect all UCRT64 DLLs used by the EXE and plugins.
prefix=/ucrt64
collect(){
  local file="$1" dll
  while IFS= read -r dll; do
    [[ -f "$prefix/bin/$dll" ]] || continue
    if [[ ! -f "$dest/$dll" ]]; then
      cp "$prefix/bin/$dll" "$dest/"
      collect "$dest/$dll"
    fi
  done < <(objdump -p "$file" | awk '/DLL Name:/{print $3}')
}
collect "$dest/Nexo.exe"
if [[ -d "$prefix/lib/gdk-pixbuf-2.0" ]]; then
  mkdir -p "$dest/lib"
  cp -r "$prefix/lib/gdk-pixbuf-2.0" "$dest/lib/"
  while IFS= read -r -d '' plugin; do collect "$plugin"; done < <(find "$dest/lib" -name '*.dll' -print0)
  if [[ -f "$prefix/bin/gdk-pixbuf-query-loaders.exe" ]]; then
    cp "$prefix/bin/gdk-pixbuf-query-loaders.exe" "$dest/"
    collect "$dest/gdk-pixbuf-query-loaders.exe"
  fi
fi
for d in icons glib-2.0 themes licenses; do
  if [[ -d "$prefix/share/$d" ]]; then cp -r "$prefix/share/$d" "$dest/share/"; fi
done
cp "$prefix/etc/ssl/certs/ca-bundle.crt" "$dest/certs/ca-bundle.crt"
cp desktop/PORTABLE.md "$dest/LEEME.md"

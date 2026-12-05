#!/bin/sh
# Try the packaged Mac command-line tool the way a user gets it: check the download, unpack
# it, then convert documents, run a PDF tool and start the MCP server.
#
#   scripts/smoke-test-macos.sh <folder with swirvo-cli-*-macos-universal.tar.gz>
#
# Runs on macOS (GitHub's Mac runners, from .github/workflows/release.yml).
set -eu

fail() { printf 'smoke test: %s\n' "$*" >&2; exit 1; }

out="$(cd "$1" && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

tarball="$(ls "$out"/swirvo-cli-*-macos-universal.tar.gz)"
(cd "$out" && shasum -a 256 -c "$(basename "$tarball").sha256")
tar -xzf "$tarball" -C "$work"
bin="$(echo "$work"/swirvo-cli-*/swirvo)"
cd "$work"

# One file for both kinds of Mac, signed, for macOS 11 on, needing nothing but macOS itself.
lipo "$bin" -verify_arch arm64 x86_64 || fail "not a universal binary: $(lipo -archs "$bin")"
codesign --verify --strict "$bin" || fail "the signature doesn't verify"
for a in arm64 x86_64; do
    minos="$(otool -arch "$a" -l "$bin" | awk '/LC_BUILD_VERSION/ { f = 1 } f && $1 == "minos" { print $2; exit }')"
    [ "$minos" = "11.0" ] || fail "$a: built for macOS ${minos:-?}, expected 11.0"
done
libs="$(otool -L "$bin" | awk 'NR > 1 && $1 !~ /^\/(usr\/lib|System\/Library)\// { print $1 }')"
[ -z "$libs" ] || fail "links libraries macOS doesn't have: $libs"

"$bin" --version

# Data, then documents through the Mac's own fonts: Markdown → Word → PDF → text.
printf 'a,b\n1,2\n' > t.csv
"$bin" convert t.csv --to json
test -s t.json || fail "no JSON"
printf '# Smoke test\n\nSome *text* in a paragraph.\n' > t.md
"$bin" convert t.md --to docx
"$bin" convert t.docx --to pdf
"$bin" convert t.pdf --to txt
grep -q 'Smoke test' t.txt || fail "the PDF's text didn't come back"
"$bin" tool pdf-watermark t.pdf --set text=DRAFT
test -s 't (watermarked).pdf' || fail "no watermarked PDF"

# The MCP server lists its tools and exits when its input ends.
echo '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' | "$bin" mcp > mcp.json
grep -q convert_files mcp.json || fail "the MCP server didn't list its tools"

# The Intel half, under Rosetta when this Mac has it.
if arch -x86_64 /usr/bin/true 2>/dev/null; then
    cp t.md intel.md
    arch -x86_64 "$bin" convert intel.md --to pdf
    test -s intel.pdf || fail "the Intel build made no PDF"
else
    echo "Rosetta isn't installed here; the Intel half was checked but not run."
fi

echo "smoke test passed"

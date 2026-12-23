#!/usr/bin/env bash
# Кладе скриншоти та вижимку з логу в гілку test-results (без перезапису історії).
set -uo pipefail
url="https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}"
out=/tmp/results
if ! git clone -q --depth 1 -b test-results "$url" "$out"; then
    git init -q "$out"
    git -C "$out" checkout -q -b test-results
    git -C "$out" remote add origin "$url"
fi
cd "$out"
git rm -q -r --ignore-unmatch . >/dev/null
cp "$GITHUB_WORKSPACE"/build-ci/run/screenshots/*.png . 2>/dev/null
cp "$GITHUB_WORKSPACE"/build-ci/run/crash-reports/* . 2>/dev/null
grep -E 'CITEST|/ERROR\]|/FATAL\]|Exception|error:|FAILED|Caused by|at dev\.|Missing|Unable to (load|parse|resolve)|game exit' \
    "$GITHUB_WORKSPACE"/game.log | head -500 > summary.txt
tail -200 "$GITHUB_WORKSPACE"/game.log > tail.txt
git add -A
git -c user.name=ci -c user.email=ci@users.noreply.github.com commit -q -m "In-game test for ${GITHUB_SHA::7}"
git push -q origin test-results

#!/bin/sh
# probe/near-wall/take.sh: the law as it lies in the working tree, committed or not, into mod/laws by tools/laws_take.sh.
cd "$(dirname "$0")/../.."; c=$(git stash create); exec tools/laws_take.sh "${c:-HEAD}"

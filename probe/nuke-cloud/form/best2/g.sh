k=0; for a in "$@"; do k=$((k+1)); CARDS=bb-$k JJ=${JJ:-j.py} X="${a#*|}" CASES="$CS" A="--size 560" bash run8.sh ${a%%|*} $M > ${a%%|*}.log 2>&1 & done; wait

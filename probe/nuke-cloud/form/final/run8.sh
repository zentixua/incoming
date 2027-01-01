# run8.sh TAG MARKS : the eight cases on the cards; RES, CARDS from outside
. ./box.sh; TAG=$1; M=$2; export E="TIGHT=.95 APART=.95 SLOPE=.45 SOFT=.4 FURROW=2 CRISP=0 ${X:-}"; RES=${RES:-144}; mkdir -p $TAG
CASES=(${CASES:-"1:0 15:0 100:0 1000:0 1:240 15:592 100:1114 1000:2400"}); set -- ${CARDS:-fin-2 fin-3}; n=$#; i=0
for b in "$@"; do ( $G put $b j.py /root/solve/j8$TAG.py >/dev/null; c=""; k=0; for q in ${CASES[@]}; do [ $((k % n)) = $i ] && c="$c $q"; k=$((k+1)); done
  $G run $b "cd /root/solve; rm -rf $TAG; mkdir -p $TAG; for q in $c; do y=\${q%%:*}; h=\${q#*:}; s=1; case \$h in *:*) s=\${h#*:}; h=\${h%:*};; esac; n=; [ \$s -gt 10 ] && n=-s\$s; RES=$RES $E timeout 1200 $PY j8$TAG.py $TAG/\$y-\$h\$n --kt \$y --hob \$h --seed \$s --marks $M ${A:-} > $TAG/\$y-\$h\$n.log 2>&1; done; tar cf $TAG.tar $TAG" --timeout 3400; $G get $b /root/solve/$TAG.tar $PWD/$TAG-$b.tar >/dev/null; tar xf $TAG-$b.tar; rm $TAG-$b.tar ) & i=$((i+1)); done; wait
grep -h -v -E '^ |Warp|Kernel|Module|path|^$' $TAG/*.log | cut -c1-260

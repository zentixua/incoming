# raid.sh tree name "opts" args: fifty strikes in ten seconds on a quarter, counted from 6 to 12 s
cd /home/user/lab; t=$1; n=$2; o=$3; shift 3; LAB_OPTS="$o" ./go.sh /home/user/$t /home/user/lab/$n raid /home/user/lab/$n every=.2 end=12 hearths=0 seed=5 count=1 tally=6 views=6:12 "$@"; grep -E "TALLY|raid:|Exception|RUNAWAY" $n.log | sed "s/^/$n: /" >> raid.txt; echo "done $n" >> raid.txt

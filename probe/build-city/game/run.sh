#!/bin/sh
# What today's planner takes of the same houses, in the game's own test server; leaves nothing in mod/. Then both side by side: results/beside.txt
set -e
cd "$(dirname "$0")/.."; H=$PWD; M=../../mod; T=$M/src/devtest/java/ua/zentix/incoming/nuclear/world/CityTodayGameTests.java
./run.sh Beside out $H/build/houses.txt
trap 'rm -f '$T EXIT; trap 'exit 130' INT TERM HUP
sed "s|@FILE@|$H/build/houses.txt|" game/CityTodayGameTests.java > $T
(cd $M && ./gradlew --daemon runGameTestServer -PgametestOnly=build_city_today) > build/game.log 2>&1 || { tail -40 build/game.log; exit 1; }
grep -o 'CITYTODAY;.*' build/game.log | sed 's/^CITYTODAY;//' > build/today.txt
BUILT=1 ./run.sh Beside ours > build/ours.txt
python3 - > results/beside.txt <<'P'
t={l.split(';')[0]:l.split(';') for l in open('build/today.txt')};o={l.split(';')[0]:l.strip().split(';') for l in open('build/ours.txt')}
print('share of the blocks gone, panes left out, %: today\'s planner, the new front with Stand; ms of a thread: today\'s, the new')
for k,v in t.items():
    w=o.get(k,['','-','-'])
    print('%-44s %6s %6s %8s %6s'%(k,v[1],w[1],v[2].split(' ')[0],w[2]))
P

# buildb.sh <tree>: builds the worktree /home/user/slab and freezes it
cd /home/user/slab/mod && ./gradlew --daemon -q matterLabClasspath devtestClasses strikeLabClasses 2>&1 | grep -E "error|warning:|BUILD" -A3 | head -40
mkdir -p /home/user/$1/mod; for d in build matter effects sandbox; do rsync -a --delete --exclude moddev $d /home/user/$1/mod/ 2>/dev/null || { rm -rf /home/user/$1/mod/$d; cp -r $d /home/user/$1/mod/; }; done; ln -sfn /home/user/slab/mod/build/moddev /home/user/$1/mod/build/moddev 2>/dev/null
rm -rf /home/user/$1/tools; cp -r ../tools /home/user/$1/; sed -i "s#/home/user/slab/mod/#/home/user/$1/mod/#g" /home/user/$1/mod/build/matter-lab.classpath

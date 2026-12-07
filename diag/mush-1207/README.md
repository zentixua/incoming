# Mushroom slots: headless-client frames (fix/mush-1207)

Vanilla client on the CPU (Mesa llvmpipe, Xvfb), 1280 x 720, 70° view, noon, camera 0 700 0 facing north, pitch up 3°.
Four 5 kt ground bursts beside the view (-2199 -77, 2199 -77, -1882 264, 1882 264: 88-98° off axis, 1.9-2.2 km) and
one 2 kt ground burst 6 km ahead (0 -6000). Shots 100 s and 120 s of scenario time after the last command; the same
commands for both runs (`INCOMING_COMMANDS` in commands.txt, `tools/client_scenario.sh commands`).

- before_*.png: origin/main 85f50b2. Slots `[#4, #5, #7, #8]`: the four flanking mushrooms; the one ahead is not drawn.
- after_*.png: fix/mush-1207. Slots `[#3 0.0297, #10 0.0623, #6 0.0043, #8 shadow]`: the mushroom ahead (#10) is drawn,
  with the flanking cap the wind carried into the left of the view; the rest only cast shadows into the frame.
- pair_*.png: before above, after below. *.log: the clients' logs (`SCENARIO shot ... nuke: ... mushrooms`).

// Gas born under a roof stands below zero in the air's w (push.csh) until the pressure of its level says how much of it comes (parted.csh, project.csh): less the more the air there is pressed, and none at the pressure that drives air out of a hole at
// VENTS (Bernoulli: half its square, here times the part of the step). What does not come is pressed together in its room. Air drawn apart takes a little more of it for a moment (215 m3 a second for 156, with 77 kg in a cave): taken at its plain amount there, a part begun so had all the gas at once and blew at 1000 m/s. All of it came once, as on open land: where the ways out were not seen, in a hall wider than they were looked for or out of sight of the
// charge, that of 2 t left by a hole of three blocks at 4900 m/s, and a quarter of the smoke was made so.
uniform float VENTS;            // m/s (Release.VENT); 0: none is marked, for a wave that throws dust takes gas away itself (hurl.csh)
#define PRESSED (.5 * VENTS * VENTS * DT)
bool pent(float gas) { return VENTS > 0. && gas < 0.; }

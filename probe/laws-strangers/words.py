"""The comments as they might read, with what the strangers guessed at said: words.py <v1 folder> <out folder>. Only comments are touched and no name; a proposal for whoever owns the language, tried on fresh readers (readers.md)."""
import sys, os, re
src, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True)
T = {f: open(f"{src}/{f}.java").read() for f in "Cause Deed Gift Guard Handle Laws News Place Reading Rule".split()}
code = lambda t: re.sub(r"\s+", " ", re.sub(r"/\*\*.*?\*/", "", t, flags=re.S))
was = {f: code(t) for f, t in T.items()}
def sub(f, a, b):
    assert T[f].count(a) == 1, (f, a); T[f] = T[f].replace(a, b)
sub("Laws", " * Units: m", """ * By itself, with no mod asking: gas and smoke rise or sink, spread through every opening and leave by it; heat goes from hot to cold; what is hot enough and has air burns and lights what is beside it; what is hot or cold enough turns into what its
 * data say (water and ice, sand and glass); what nothing holds falls, breaks what it falls on and lies down as blocks. Not done here, the game's or a mod's: where the game's water stands and runs, what is seen and what is played (it tells the pressure,
 * it plays no sound and draws nothing), how a craft or a creature moves of its own. Sudden cold cracks nothing by itself: it only makes brittle.
 * Words: which substances there are and what each is (gas, dust or lump, its weight, what it burns with and lights at, what it becomes), and what a block is made of, a mod's too, is data that any mod may bring beside its jar.
 * Units: m""")
sub("Gift", "At once it is a blast, and very little of it a sound: what is heard is the pressure that arrives. What is to warm says over what time.", "Said without a time it comes at once and is a blast: to warm a thing, say {@link #over}. A few joules at once are only a sound, for a sound is pressure that arrives. It is spread over whole blocks: a small flame of few watts warms a block of air by next to nothing and lights nothing by this.")
sub("Gift", "J that go by sight and stop at what they meet; not below 0.", "J that go out to all sides by sight and stop at what they meet, which they warm and may light; not below 0. What is seen by it is the game's.")
sub("Gift", "Below 0 takes what is loose there", "A lump (iron, stone) stays one thing, starts at the middle and flies as one; dust, gas and what runs is spread. Below 0 takes what is loose there")
sub("Cause", '"blocks", "creatures"', '"blocks" (nothing of it bears on them, and its rules do not hold for them), "creatures"')
sub("Cause", "or the id of one body.", "or the id of one body (neither harm nor push of it reaches that one: to move it, take a cause that does not spare it).")
sub("Rule", '"air": how dense the open air is, its pressure and oxygen with it.', '"air": how dense the open air is, its pressure and oxygen with it; a room that is shut keeps its own.')
sub("Rule", '"ground" m/s2 of its shaking now, "wind" m/s, along', '"ground" m/s2, the strongest of its shaking, to and fro, "wind" m/s: the air there is driven to it, presses on what stands in its way and takes along what is loose; where walls shut it in it is still. All along')
sub("Place", "a position in it. */", "a position in it. In a creature's frame 0, 0, 0 with a ball of radius 0 is that creature, and the block it stands in. Two places are equal when all of it is. */")
sub("Reading", "/** \"pressure\" Pa over that of the open air at this place,", "/** \"pressure\" Pa over that of the open air at this place (a full cabin: 0 on the ground, 101325 in a place without air),")
sub("Reading", '"warmth" K', '"peak" the highest of it in the last second, for a front passes between two ticks, "speed" m/s of a frame, a flying piece too, "warmth" K')
for f, t in T.items():
    assert code(t) == was[f], f
    open(f"{out}/{f}.java", "w").write(t)
print("names and methods untouched")

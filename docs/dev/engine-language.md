# The engine's language, for mods

For authors of mods. The engine (working name Stihiya) makes blocks behave as matter: what presses on them, what they bear, what falls and how it lies. Your mod names a **cause**: so many kilograms here, so much push there, this wood bears half. The engine
works out the **consequences**, by the same laws for everybody. You never say how large a hole is or which wall falls.

**State.** The language is `ua.zentix.laws.v1`, in the jar of the library `zentix_effects`. It is experimental: a name may still change until our own mods have lived on it for a release, and only then is it frozen and offered to others. In the game the engine is off
unless it is started with `-Dzentix.laws=true` (our tests: `runGameTestServer -Pengine`; `runPartsTest` always has it), and where it is off `LawsOf.level` answers `null`: ask for that.

Each word is explained where it stands: `mod/laws/src/main/java/ua/zentix/laws/v1`, [`Laws`](../../mod/laws/src/main/java/ua/zentix/laws/v1/Laws.java) first. Here is how they go together.

## The words
| You say | It means |
|---|---|
| `laws.give(gift, seconds)` | so much is put into the world, so many seconds from now: kilograms of a substance, joules of heat, a push in N·s (`over` a time or `steady` too) |
| `laws.hold(rule)` | here a number is another one while this lasts: `times` `"density"`, `"bears"` or one of `"pull"`, `"crush"`, `"shear"`, each also of one substance (`"bears/wood"`) |
| `laws.touched(from, to, cause)` | I changed these blocks myself in this tick: judge what hung on them, in my name |
| `laws.told(word, ear)` | tell me after it is done: `"broken"`, `"laid"`, `"struck"`, for each block; `"done"` once a deed has given all it had: what follows from it may still be falling, and one you `end` tells nothing |
| `laws.guard(guard, words)` | ask me before: `true` keeps the block (`"broken"`) or the place free (`"laid"`) |
| `laws.read(place)`, `laws.why(place)` | what is there; why the last changes there were made, for five minutes |

`give` and `hold` return a `Deed`: change it, end it, find it again after a restart by `laws.deeds("yourmod")`: rules hold on, a `steady` gift sleeps until you `change` it. Every gift and rule carries a `Cause`: your mod, an id of the event, the player. All that follows, a roof that falls a second later too, is done in
that name, and claim mods are asked with it. `cause.spares("blocks")`, `"creatures"`, `"falls"`, `"fire"` or one body's id says what it does not do.

Worlds, block positions and entities become places by `LawsOf` (`ua.zentix.world`), the only class of the two packages that names Minecraft.

## Three examples
They are compiled and played with our tests: `mod/effects/src/lab/java/stranger`.

### Something that goes off
Give a burst as soon as you know of it, a fuse or a flight ahead. The engine works meanwhile, and the ruin is in time.
```java
/** A bomb with a clock. It is said when it is armed, so the engine has worked out its ruin by the time it goes off. */
public final class ClockBomb {
    static Deed arm(ServerLevel level, BlockPos at, UUID player, double kg, double seconds) {
        Laws laws = LawsOf.level(level);
        if (laws == null) return null; // the engine is off in this world
        Cause cause = Cause.of("clockbomb", UUID.randomUUID(), player);
        return laws.give(Gift.at(LawsOf.spot(level, at), 0, cause).put("tnt", kg), seconds);
    }

    /** In time: nothing has happened, and nobody was asked or told. */
    static void defuse(Deed bomb) {
        bomb.end();
    }
}
```

### Something that weakens
No block is broken by the mod. A build stands as it was found, however bold, until a change asks more of it than it bears.
```java
/** Wood in a ball bears less and less. The mod says how much is left of it; what then comes down is the engine's to say. */
public final class Woodworm {
    private final Rule here;
    private final Deed deed;

    Woodworm(ServerLevel level, BlockPos middle, double radius) {
        Laws laws = LawsOf.level(level);
        Cause cause = Cause.of("woodworm", UUID.randomUUID(), null);
        here = Rule.at(LawsOf.spot(level, middle), radius, cause);
        deed = laws.hold(here.times("bears/wood", .9));
    }

    /** @param left of its strength, 0 to 1 */
    void eats(double left) {
        deed.change(here.times("bears/wood", left));
    }

    /** What still stands has its strength back. */
    void poisoned() {
        deed.end();
    }
}
```

### Something that listens
Ears and guards live until the world closes: set them when it opens (`LevelEvent.Load`). They are called on the server's thread, so answer at once.
```java
/** A block that nothing of the engine's breaks, and a list of what was broken round it, by whom and why. */
public final class Safe implements AutoCloseable {
    final List<String> damage = new ArrayList<>();
    private final Handle guard, ear;

    Safe(ServerLevel level, BlockPos at) {
        Laws laws = LawsOf.level(level);
        Place here = LawsOf.spot(level, at);
        guard = laws.guard(proposed -> proposed.at().equals(here), "broken");
        ear = laws.told("broken", n -> damage.add(n.text("was") + " " + n.text("why") + ", " + n.cause().mod()));
    }

    @Override
    public void close() {
        guard.close();
        ear.close();
    }
}
```

## Your own substance
Data beside your jar, `data/<yourmod>/zentix_laws/substance/<name>.json`, said as `yourmod:name`:
```json
{ "bursts": 9.2e6, "density": 1650 }
```
`bursts` is the energy of its blast in J/kg (TNT: 4.6e6). All words: `Substances`. What your blocks are made of is the data map `zentix_effects:facts` ([guide](../guide/packs.md#strength-against-a-blast-the-facts-data-map)); without an entry it is guessed from the block's traits.

## What to count on
- Any thread may call. Nothing happens within the call, nor before the next tick.
- The order of calls means nothing: gifts add up, rules multiply.
- Nothing is loaded. Land that is not in memory is owed what comes to it and gets it when it is there; a reading of it says `known() == false`.
- A word nobody knows in what is given, held, spared, told or guarded, a place in another world or a number that is none throws in the call that brings it. A reading answers `NaN`, and a wrong word in a substance's file is an error in the log.
- One refusal, by a claim or a guard, keeps the block from that deed for good.
- Which block breaks may differ from version to version, and so may where a flying piece lands from run to run.

## Refused today
The engine has no law for these yet. They throw `UnsupportedOperationException` in the call, never half done:

| Word | Not yet |
|---|---|
| `put` | a substance that does not burst, laid or let out; over a time; thrown by a `push` in the same gift |
| `heat` | over a time; below 0. At once it is a blast, not a fire |
| `light` | at all |
| `push` | on all that is round a body (on the body alone it works) |
| `times` | `"weight"`, `"air"` |
| `plus` | `"weight"`, `"wind"`, `"ground"` |
| `sticks`, a rule round a body | at all |
| `touched` | on blocks of what moves |

Accepted, and silent so far: `"turned"` is never told or asked. `"struck"` is told of blocks, not of creatures. Of a place `read` knows `"kg"`, `"bears"`, `"peak"`, `"weight"`, `"wind"` and, by `text`, `"matter"`; of a body `"speed"` and `"wind"`. A frame is a creature or another entity: on a craft of Sable or a flying piece a gift waits for ever.

A burst given here takes blocks that are built, and nothing else yet: its light, sound, harm to creatures, crater and its reach to craft still hang on our own explosions (`WorldLaws.onBurst` is where they will join).

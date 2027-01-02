# Small cases against the front between walls (#1780)

Made by a fresh reader of `Ways.java` at 0d78aa7d0; kept as they were written. To run one, compile it against a tree with that file: `probe/laws-lead/joined/*.java`, `laws-lead/twenty/*.java`, and the built classes of `laws-solid-c`, `laws-one/house`, `laws-one/solid`. Each also with `-Dways=false`.

| Program | Shows |
|---|---|
| `Hole1` | a charge in a house's outer wall: houses 8 to 16 blocks across open ground get up to 240 times the peak |
| `Nh` | a closed corridor one wide with a door beside the charge: peaks that are no number |
| `Turn` | the same scene turned and mirrored: another front |
| `Li`, `Lb` | the same world, more or fewer blocks listed: another front near the charge, other blocks lost |
| `P2`, `Jump` | one block far off switches a way on |

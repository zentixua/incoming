/**
 * Where the account meets its solvers. Each interface is one solver; whoever builds one puts it into {@link ua.zentix.laws.seam.Solvers} in place of the plain stand-in of {@code ua.zentix.laws.plain}, and nothing else changes.
 * <p>What holds for all of them: they are asked by any thread, by several at once, and keep nothing that could change an answer (a cache may be lost at any moment); they never wait and never load; the same question has the same answer on every
 * machine ({@code StrictMath}, sums in a fixed order, no chance but from the cause's id); no answer hangs on where in the world it is, nor on the order in which anything was listed. Whatever goes by a substance's name is in a sorted map, for the order of sums is part of the answer. SI units, one block is one metre, y up, seconds of play.
 * Faces are numbered 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z.
 */
package ua.zentix.laws.seam;

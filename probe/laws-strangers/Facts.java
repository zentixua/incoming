/** Lines of data for words the strangers guessed and the rough core has none for. Data, no code: numbers of handbooks, rounded; "l" stands only, "d" lies as dust, "g" gas. Which of these words exist is a question for the real table. */
final class Facts {
    static void add() {
        for (String s : """
            lead s 11300 200000 - 0 0 0 - 0
            wood s 600 12000 570 15e6 1.1 .3 char .1
            dirt s 1500 8000 - 0 0 0 - 0
            obsidian s 2600 100000000 - 0 0 0 - 0
            leaves s 60 800 520 15e6 1.1 .3 ash .1
            wool s 130 3000 570 15e6 1.1 .3 ash .1
            snow d 200 - - 0 0 0 - 0
            water d 1000 - - 0 0 0 - 0
            steam g .6 - - 0 0 0 - 0
            air g 1.2 - - 0 0 0 - 0
            nitrogen_dioxide g 1.9 - - 0 0 0 - 0
            warehousetwelve:nitrogen_dioxide g 1.9 - - 0 0 0 - 0
            fence s 600 2000 570 15e6 1.1 .3 char .1
            bags s 1000 20000 - 0 0 0 - 0
            """.split("\n")) if (!s.isBlank()) Rough.fact(s);
    }
}

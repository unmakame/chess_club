import unittest
import bbchess_engine as engine


class EngineTest(unittest.TestCase):
    def test_formats(self):
        for size in range(2, 33):
            players = list(range(1, size + 1))
            for fmt in ("swiss", "knockout"):
                history = []
                pairs = set()
                for r in range(1, 1 + (size - 1).bit_length()):
                    games = engine.schedule(players, fmt, history)
                    seats = set()
                    for number, w, b in games:
                        self.assertEqual(number, r)
                        self.assertNotIn(w, seats)
                        seats.add(w)
                        if b:
                            self.assertNotIn(b, seats)
                            seats.add(b)
                            pair = tuple(sorted((w, b)))
                            self.assertNotIn(pair, pairs)
                            pairs.add(pair)
                        history.append((r, w, b, "1-0"))
                    if fmt == "swiss":
                        self.assertEqual(set(players), seats)
                self.assertEqual(engine.schedule(players, fmt, history), [])

    def test_analytics_and_validation(self):
        self.assertEqual(engine.elo(1500, 1500, 1), 1516)
        self.assertEqual(engine.puzzle_difficulty(2, 2), 0.25)
        with self.assertRaises(ValueError):
            engine.schedule([1, 1])


if __name__ == "__main__":
    unittest.main()

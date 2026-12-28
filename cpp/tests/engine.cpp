#include "tournament.hpp"
#include <gtest/gtest.h>
#include <set>
using namespace bbchess;

TEST(Circle, AllFieldSizes) {
    for (int n = 2; n <= 32; ++n) {
        Tournament e{Format::single, {}, {}};
        for (int p = 1; p <= n; ++p)
            e.players.push_back(p);
        for (auto format : {Format::single, Format::double_round}) {
            e.format = format;
            std::map<int, std::set<PlayerId>> seats;
            std::set<std::pair<PlayerId, PlayerId>> pairs;
            std::map<PlayerId, int> balance;
            auto games = schedule(e);
            EXPECT_EQ(games.size(), n * (n - 1) / (format == Format::single ? 2 : 1));
            for (auto g : games) {
                EXPECT_TRUE(seats[g.round].insert(g.white).second);
                EXPECT_TRUE(seats[g.round].insert(g.black).second);
                EXPECT_TRUE(pairs.emplace(g.white, g.black).second);
                ++balance[g.white];
                --balance[g.black];
            }
            for (auto [p, b] : balance)
                EXPECT_LE(std::abs(b), format == Format::single ? 1 : 0);
        }
    }
}
TEST(Statistics, OpponentScores) {
    Tournament e{Format::single, {1, 2, 3}, {{1, 1, 2, Result::white}, {2, 2, 3, Result::draw}}};
    auto s = statistics(e);
    EXPECT_EQ(s[2].buchholz, 1.5);
    EXPECT_EQ(s[2].sonneborn, 0.25);
}

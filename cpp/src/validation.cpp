#include "tournament.hpp"
#include <set>
#include <stdexcept>

namespace bbchess {
void validate(const Tournament &event) {
    std::set<PlayerId> roster(event.players.begin(), event.players.end());
    if (roster.size() != event.players.size() || roster.size() < 2 || roster.size() > 32 ||
        *roster.begin() <= 0)
        throw std::invalid_argument("Expected 2..32 distinct positive player IDs");
    std::map<int, std::set<PlayerId>> seats;
    for (const auto &g : event.history) {
        if (g.round < 1 || !roster.contains(g.white) || !seats[g.round].insert(g.white).second ||
            (g.black && (!roster.contains(g.black) || !seats[g.round].insert(g.black).second)) ||
            (!g.black && g.result != Result::white) ||
            (event.format == Format::knockout && g.result == Result::draw))
            throw std::invalid_argument("Invalid game history");
    }
}
} // namespace bbchess

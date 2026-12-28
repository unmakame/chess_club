#include "tournament.hpp"
#include <algorithm>
#include <bit>
#include <cmath>
#include <set>
#include <span>
#include <stdexcept>
#include <tuple>
#include <boost/graph/adjacency_list.hpp>
#include <boost/graph/max_cardinality_matching.hpp>

namespace bbchess {
namespace {
using Pair = std::pair<PlayerId, PlayerId>;
Pair key(PlayerId a, PlayerId b) { return std::minmax(a, b); }

std::vector<Game> circle(const Tournament &event) {
    auto seats = event.players;
    const auto n = seats.size();
    std::map<PlayerId, int> index;
    for (int i = 0; i < static_cast<int>(n); ++i)
        index[seats[i]] = i;
    if (n % 2)
        seats.push_back(0);
    const int rounds = static_cast<int>(seats.size()) - 1;
    std::vector<Game> games;
    for (int r = 1; r <= rounds; ++r) {
        for (int i = 0; i <= rounds / 2; ++i) {
            auto w = seats[i], b = seats[rounds - i];
            if (!w || !b)
                continue;
            // Orient the complete graph cyclically in original registration order.
            const auto distance = (index[b] + n - index[w]) % n;
            if (distance > n / 2 || (2 * distance == n && index[w] > index[b]))
                std::swap(w, b);
            games.push_back({r, w, b});
        }
        std::rotate(seats.begin() + 1, seats.end() - 1, seats.end());
    }
    if (event.format == Format::double_round) {
        auto first = games;
        for (auto g : first)
            games.push_back({g.round + rounds, g.black, g.white});
    }
    return games;
}

// Prefer a fresh opponent only when the remaining field still has a full matching.
bool pairable(std::span<const PlayerId> field, const std::set<Pair> &met) {
    using Graph = boost::adjacency_list<boost::vecS, boost::vecS, boost::undirectedS>;
    if (field.empty() || met.empty())
        return true;
    Graph graph(field.size());
    for (size_t i = 0; i < field.size(); ++i)
        for (size_t j = i + 1; j < field.size(); ++j)
            if (!met.contains(key(field[i], field[j])))
                boost::add_edge(i, j, graph);
    std::vector<Graph::vertex_descriptor> mate(field.size());
    boost::edmonds_maximum_cardinality_matching(graph, mate.data());
    return boost::matching_size(graph, mate.data()) * 2 == field.size();
}
} // namespace

std::vector<Game> schedule(const Tournament &event) {
    const auto stats = statistics(event);
    if (event.format == Format::single || event.format == Format::double_round) {
        if (!event.history.empty())
            throw std::invalid_argument("Circle schedule requires empty history");
        return circle(event);
    }
    auto field = event.players;
    std::set<Pair> met;
    std::map<int, std::vector<Game>> rounds;
    for (const auto &game : event.history)
        rounds[game.round].push_back(game);
    int round = 1;
    for (const auto &[number, games] : rounds) {
        if (number != round || field.size() < 2)
            throw std::invalid_argument("Invalid round sequence");
        std::set<PlayerId> missing(field.begin(), field.end());
        int byes = 0;
        for (const auto &g : games) {
            if (!missing.erase(g.white) || (g.black && !missing.erase(g.black)))
                throw std::invalid_argument("Unexpected participant");
            if (!g.black)
                ++byes;
            if (g.result == Result::pending)
                throw std::invalid_argument("Round is incomplete");
            if (!g.black)
                continue;
            met.insert(key(g.white, g.black));
            if (event.format == Format::knockout)
                std::erase(field, g.result == Result::white ? g.black : g.white);
        }
        if (!missing.empty() || byes > 1)
            throw std::invalid_argument("Incomplete round");
        ++round;
    }
    if (field.size() < 2 || (event.format == Format::swiss &&
                             round > static_cast<int>(std::bit_width(unsigned(field.size() - 1)))))
        return {};
    std::ranges::stable_sort(field, {}, [&](PlayerId p) { return -stats.at(p).points; });
    std::vector<Game> games;
    if (field.size() % 2) {
        auto candidates = field;
        std::ranges::stable_sort(
            candidates, {}, [&](PlayerId p) { return std::tuple(stats.at(p).byes, stats.at(p).points, p); });
        auto bye = candidates.front();
        for (auto p : candidates) {
            if (stats.at(p).byes != stats.at(bye).byes)
                break;
            auto rest = field;
            std::erase(rest, p);
            if (pairable(rest, met)) {
                bye = p;
                break;
            }
        }
        games.push_back({round, bye, 0, Result::white});
        std::erase(field, bye);
    }
    struct Candidate {
        PlayerId id;
        std::tuple<bool, double, int> priority;
    };
    std::vector<Candidate> candidates;
    candidates.reserve(field.size());
    while (!field.empty()) {
        auto a = field.front();
        const auto &player = stats.at(a);
        candidates.clear();
        for (auto id : std::span(field).subspan(1)) {
            const auto &opponent = stats.at(id);
            candidates.push_back({id, {met.contains(key(a, id)), std::abs(player.points - opponent.points),
                                       -std::abs(player.balance - opponent.balance)}});
        }
        // Keep this order for the next pair as well, including ties.
        std::ranges::stable_sort(candidates, {}, &Candidate::priority);
        field.clear();
        for (const auto &candidate : candidates)
            field.push_back(candidate.id);

        auto b = field.front();
        if (!met.empty() && field.size() > 1) {
            for (const auto &candidate : candidates) {
                if (std::get<0>(candidate.priority))
                    break;
                auto rest = field;
                std::erase(rest, candidate.id);
                if (pairable(rest, met)) {
                    b = candidate.id;
                    break;
                }
            }
        }
        std::erase(field, b);
        if (player.balance > stats.at(b).balance)
            std::swap(a, b);
        games.push_back({round, a, b});
    }
    return games;
}
} // namespace bbchess

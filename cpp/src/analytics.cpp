#include "tournament.hpp"
#include <cmath>
#include <stdexcept>

namespace bbchess {
std::map<PlayerId, Player> statistics(const Tournament &event) {
    validate(event);
    std::map<PlayerId, Player> rows;
    for (auto p : event.players)
        rows.try_emplace(p, Player{p});
    for (const auto &g : event.history) {
        auto &w = rows.at(g.white);
        if (!g.black) {
            ++w.byes;
            if (event.format == Format::swiss)
                ++w.points;
            continue;
        }
        auto &b = rows.at(g.black);
        ++w.balance;
        --b.balance;
        if (g.result == Result::pending)
            continue;
        ++w.played;
        ++b.played;
        if (g.result == Result::draw) {
            ++w.draws;
            ++b.draws;
            w.points += 0.5;
            b.points += 0.5;
        } else {
            auto &winner = g.result == Result::white ? w : b;
            auto &loser = g.result == Result::white ? b : w;
            ++winner.points;
            ++winner.wins;
            ++loser.losses;
        }
    }
    for (const auto &g : event.history) {
        if (!g.black || g.result == Result::pending)
            continue;
        auto &w = rows.at(g.white);
        auto &b = rows.at(g.black);
        w.buchholz += b.points;
        b.buchholz += w.points;
        w.sonneborn += b.points * (g.result == Result::draw ? 0.5 : g.result == Result::white);
        b.sonneborn += w.points * (g.result == Result::draw ? 0.5 : g.result == Result::black);
    }
    return rows;
}

double elo(double rating, double opponent, double score, double k) {
    if (!std::isfinite(rating) || !std::isfinite(opponent) || !std::isfinite(k) || k <= 0 ||
        !(score == 0 || score == 0.5 || score == 1))
        throw std::invalid_argument("Invalid Elo inputs");
    return rating + k * (score - 1 / (1 + std::pow(10., (opponent - rating) / 400)));
}
double puzzle_difficulty(int attempts, int solves) {
    if (solves < 0 || solves > attempts)
        throw std::invalid_argument("Invalid attempt counts");
    return (attempts - solves + 1.) / (attempts + 2.);
}
} // namespace bbchess

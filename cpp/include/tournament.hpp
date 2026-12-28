#pragma once
#include <cstdint>
#include <map>
#include <span>
#include <vector>

namespace bbchess {
using PlayerId = std::int64_t;
enum class Format { single, double_round, swiss, knockout };
enum class Result { pending, white, draw, black };
struct Game {
    int round;
    PlayerId white, black; // Zero black denotes a pairing bye.
    Result result = Result::pending;
};
struct Tournament {
    Format format;
    std::vector<PlayerId> players;
    std::vector<Game> history;
};
struct Player {
    PlayerId id;
    int played{}, wins{}, draws{}, losses{}, balance{}, byes{};
    double points{}, buchholz{}, sonneborn{};
};
void validate(const Tournament &event);
std::vector<Game> schedule(const Tournament &event);
std::map<PlayerId, Player> statistics(const Tournament &event);
double elo(double rating, double opponent, double score, double k);
double puzzle_difficulty(int attempts, int solves);
} // namespace bbchess

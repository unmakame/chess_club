#include "tournament.hpp"
#include <pybind11/pybind11.h>
#include <pybind11/stl.h>

namespace py = pybind11;
using namespace bbchess;
using History = std::vector<std::tuple<int, PlayerId, PlayerId, std::optional<std::string>>>;
namespace {
Tournament decode(std::vector<PlayerId> players, const std::string &format, const History &history) {
    static const std::map<std::string, Format> formats{{"single", Format::single},
                                                       {"double", Format::double_round},
                                                       {"swiss", Format::swiss},
                                                       {"knockout", Format::knockout}};
    static const std::map<std::string, Result> results{
        {"1-0", Result::white}, {"0-1", Result::black}, {"1/2-1/2", Result::draw}};
    if (!formats.contains(format))
        throw std::invalid_argument("Unknown tournament format");
    Tournament event{formats.at(format), std::move(players), {}};
    for (const auto &[r, w, b, result] : history) {
        if (result && !results.contains(*result))
            throw std::invalid_argument("Unknown result");
        event.history.push_back({r, w, b, result ? results.at(*result) : Result::pending});
    }
    return event;
}
} // namespace
PYBIND11_MODULE(bbchess_engine, m) {
    m.def(
        "schedule",
        [](std::vector<PlayerId> players, const std::string &format, const History &history) {
            std::vector<std::tuple<int, PlayerId, PlayerId>> rows;
            for (auto g : schedule(decode(std::move(players), format, history)))
                rows.emplace_back(g.round, g.white, g.black);
            return rows;
        },
        py::arg("players"), py::arg("format") = "single", py::arg("history") = History{});
    m.def(
        "statistics",
        [](std::vector<PlayerId> players, const std::string &format, const History &history) {
            py::dict rows;
            for (auto [id, s] : statistics(decode(std::move(players), format, history))) {
                using namespace pybind11::literals;
                rows[py::int_(id)] =
                    py::dict("played"_a = s.played, "wins"_a = s.wins, "draws"_a = s.draws,
                             "losses"_a = s.losses, "balance"_a = s.balance, "byes"_a = s.byes,
                             "points"_a = s.points, "buchholz"_a = s.buchholz, "sonneborn"_a = s.sonneborn);
            }
            return rows;
        },
        py::arg("players"), py::arg("format"), py::arg("history"));
    m.def("elo", &elo, py::arg("rating"), py::arg("opponent"), py::arg("score"), py::arg("k") = 32.);
    m.def("puzzle_difficulty", &puzzle_difficulty, py::arg("attempts"), py::arg("solves"));
}

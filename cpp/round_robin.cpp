#include "tournament.hpp"
#include <iostream>
#include <stdexcept>

int main() {
    int count;
    if (!(std::cin >> count) || count < 2 || count > 32)
        return 1;
    bbchess::Tournament event{bbchess::Format::single, {}, {}};
    for (int i = 0; i < count; ++i) {
        bbchess::PlayerId id;
        if (!(std::cin >> id))
            return 1;
        event.players.push_back(id);
    }
    try {
        for (const auto &g : schedule(event))
            std::cout << g.round << ' ' << g.white << ' ' << g.black << '\n';
    } catch (const std::invalid_argument &) {
        return 1;
    }
    return 0;
}

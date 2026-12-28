FROM node:24-alpine AS frontend
WORKDIR /club/frontend
RUN npm install --global pnpm@11.25.0
COPY frontend/package.json frontend/pnpm-lock.yaml frontend/pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY frontend/src ./src
RUN pnpm run build

FROM python:3.12-slim AS tournament
RUN apt-get update && apt-get install -y --no-install-recommends cmake make g++ libboost-dev && rm -rf /var/lib/apt/lists/*
RUN pip install --no-cache-dir pybind11==2.13.6
WORKDIR /build
COPY CMakeLists.txt .
COPY cpp ./cpp
RUN cmake -S . -B out -DCMAKE_BUILD_TYPE=Release -DBUILD_TESTING=OFF -Dpybind11_DIR="$(python -m pybind11 --cmakedir)" && cmake --build out -j2

FROM python:3.12-slim
RUN apt-get update && apt-get install -y --no-install-recommends stockfish && rm -rf /var/lib/apt/lists/*
ENV STOCKFISH_PATH=/usr/games/stockfish
WORKDIR /club
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
COPY --from=frontend /club/static/bbchess.js ./static/bbchess.js
COPY --from=tournament /build/out/round_robin ./bin/round_robin
COPY --from=tournament /build/out/bbchess_engine*.so ./
CMD ["python","club.py","--help"]

import os
import shutil
from pathlib import Path
from threading import BoundedSemaphore

from flask import jsonify, request, session, get_flashed_messages
import secrets

_engine_slots = BoundedSemaphore(2)


def mobile_request():
    return request.headers.get("Accept") == "application/vnd.bbchess.mobile+json"


def mobile_payload(name, data):
    if name == "hall":
        return dict(tables=data["tables"], csrf=data["csrf"])
    if name == "reserve":
        return {key: data[key] for key in ("day", "start", "end", "s", "e", "available",
                "tariffs", "discount", "interval_error", "key", "csrf")}
    if name == "profile":
        return dict(name=(data["account"] or {}).get("username"), csrf=data["csrf"])
    if name == "error":
        return dict(error=data["message"])


def install(app):
    @app.after_request
    def mobile_action_response(response):
        if (mobile_request() and response.status_code == 303 and request.endpoint in
                {"local_login", "register", "logout", "delete_account", "action"}):
            errors = [message for category, message in get_flashed_messages(with_categories=True)
                      if category == "error"]
            return app.make_response((dict(csrf=session.setdefault("token", secrets.token_urlsafe(24)),
                                           location=response.location, error=errors[0] if errors else None),
                                      400 if errors else 200))
        return response

    @app.route("/mobile/game", methods=["GET", "POST"])
    def mobile_game():
        import chess
        import chess.engine

        board = chess.Board()
        moves = request.form.get("moves", "").split()
        if request.method == "POST":
            if not moves or len(moves) % 2 != 1 or len(moves) > 1023:
                return jsonify(error="Проверьте историю партии."), 400
            try:
                for move in moves:
                    if board.is_game_over(claim_draw=True) or not board.is_legal(chess.Move.from_uci(move)):
                        raise ValueError
                    board.push_uci(move)
            except ValueError:
                return jsonify(error="Недопустимый ход."), 400

        reply = None
        if board.turn == chess.BLACK and not board.is_game_over(claim_draw=True):
            if not _engine_slots.acquire(blocking=False):
                return jsonify(error="Движок занят. Повторите ход."), 503
            try:
                binary = os.getenv("STOCKFISH_PATH") or shutil.which("stockfish")
                command = binary or ["node", str(Path(__file__).parent / "static/stockfish/stockfish-19-lite-single.js")]
                with chess.engine.SimpleEngine.popen_uci(command, timeout=8) as engine:
                    engine.configure({"Skill Level": min(12, 2 + len(moves) // 6)})
                    move = engine.play(board, chess.engine.Limit(time=0.25)).move
                    reply = move.uci()
                    board.push(move)
            except (OSError, TimeoutError, chess.engine.EngineError):
                return jsonify(error="Stockfish недоступен. Повторите ход позже."), 503
            finally:
                _engine_slots.release()
        result = board.outcome(claim_draw=True)
        status = "Ваш ход" if not board.is_check() else "Вам шах"
        if result:
            status = {True: "Вы победили", False: "Победил Stockfish", None: "Ничья"}[result.winner]
        return jsonify(csrf=session.setdefault("token", secrets.token_urlsafe(24)), fen=board.board_fen(), legal=[] if result else [m.uci() for m in board.legal_moves],
                       moves=" ".join(moves + ([reply] if reply else [])), status=status)

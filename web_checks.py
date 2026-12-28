import json
import re
from datetime import timedelta
from uuid import uuid4
from urllib.parse import urlparse

import checks
from web import app
from db import connect
from tournaments import make_schedule


class WebChecks(checks.ClubChecks):
    def test_account_deletion_anonymizes_linked_records_and_revokes_old_session(self):
        client = app.test_client()
        stale = app.test_client()
        client.get("/profile")
        with client.session_transaction() as current:
            csrf = current["token"]
        email = f"{uuid4().hex}@example.test"
        self.assertEqual(client.post("/account/register",data={
            "csrf":csrf,"name":"Участник теста","email":email,"password":"Test-password-2026!",
        }).status_code,303)
        client.get("/profile")
        with client.session_transaction() as current:
            csrf,member = current["token"],current["member"]
        stale.set_cookie("session",client.get_cookie("session").value)
        analysis = {"csrf":csrf,"game_id":str(uuid4()),"losses":"40 100"}
        self.assertEqual(client.post("/training/game-analysis",data=analysis).status_code,200)
        later = timedelta(days=7)
        with connect(True) as db:
            booking = db.execute("SELECT hold(%s,24,1,%s,%s,%s)",
                                 (member,self.start+later,self.end+later,uuid4())).fetchone()[0]
        self.assertEqual(client.post("/account/delete",data={"csrf":csrf,"confirmation":"нет"}).status_code,303)
        with client.session_transaction() as current:
            self.assertEqual(current["member"],member)
        self.assertEqual(client.post("/account/delete",data={"csrf":csrf,"confirmation":"удалить"}).status_code,303)
        self.assertIsNone(self.scalar("SELECT email FROM visitor WHERE id=%s",(member,)))
        self.assertEqual(self.scalar("SELECT name FROM visitor WHERE id=%s",(member,)),"Удалённый аккаунт")
        self.assertEqual(self.scalar("SELECT count(*) FROM club_account WHERE visitor_id=%s",(member,)),0)
        self.assertEqual(self.scalar("SELECT count(*) FROM training_game_analysis WHERE visitor_id=%s",(member,)),0)
        self.assertEqual(self.scalar("SELECT visitor_id FROM booking WHERE id=%s",(booking,)),member)
        self.assertEqual(stale.post("/training/game-analysis",data=analysis).status_code,403)

    def test_reservation_interval_and_expired_hold(self):
        client = app.test_client()

        def reservation(**query):
            response = client.get("/reserve",query_string={"day":self.start.date(),**query})
            self.assertEqual(response.status_code,200)
            return json.loads(re.search(r'id="page-data">(.*?)</script>',response.get_data(as_text=True),re.S)[1])

        for query in ({"day":"not-a-date"},{"start":"12:05"},{"end":"12:30"},{"start":"22:00"}):
            self.assertTrue(reservation(**query)["interval_error"])
        with connect(True) as db:
            hold = db.execute("SELECT hold(1,23,1,%s,%s,%s)",(self.start,self.end,uuid4())).fetchone()[0]
        self.assertNotIn(23,[table["id"] for table in reservation()["available"]])
        with connect(True) as db:
            db.execute("UPDATE booking SET hold_until=now()-interval '1 second' WHERE id=%s",(hold,))
        result = reservation(t=23,end="13:30")
        self.assertIn(23,[table["id"] for table in result["available"]])
        self.assertEqual((result["selected_table"],result["minutes"]),(23,90))
        self.assertEqual(client.post("/action/hold",data={"csrf":"неверно"}).status_code,403)
        response = client.post("/action/hold",data={
            "csrf":result["csrf"],"starts":result["s"],"ends":result["e"],"request_key":result["key"],
            "visitor_id":"1","table_id":"23","tariff_id":"0",
        })
        self.assertEqual(response.status_code,303)
        self.assertIn("end=13:30",response.location.replace("%3A",":"))
        self.assertIn("t=23",response.location)

    def test_training_attempts_and_personal_recommendations(self):
        client = app.test_client()
        fields = {"csrf":"training-test"}
        with client.session_transaction() as current:
            current["member"] = 15
            current["token"] = fields["csrf"]
        game = {"game_id":str(uuid4()), "losses":"40 160 100", **fields}
        for _ in range(2):
            self.assertEqual(client.post("/training/game-analysis",data=game).status_code,200)
        self.assertEqual(self.scalar("SELECT count(*) FROM training_game_analysis WHERE visitor_id=15"),1)

        for move in ("e5d7","e5d7 e5f7"):
            attempt = {"attempt_id":str(uuid4()), "lesson_id":"fork", "moves":move, **fields}
            for _ in range(2):
                first = client.post("/training/attempt",data=attempt).get_json()
        self.assertEqual(first["mode"],"initial")
        self.assertEqual(len(first["history"]),2)
        self.assertEqual(first["history"][0],{
            "lesson_id":"fork","theme":"fork","difficulty":1,"solved":True,"errors":1,"engine_loss":100,
        })
        self.assertNotIn("fork",{item["id"] for item in first["items"]})

        for index in range(6):
            attempt = {"attempt_id":str(uuid4()), "lesson_id":"mate",
                       "moves":"e1e8" if index%2 else "e1e7", **fields}
            latest = client.post("/training/attempt",data=attempt).get_json()
        self.assertEqual(latest["mode"],"learned")
        self.assertEqual(len(latest["history"]),8)
        with client.session_transaction() as current:
            current["member"] = 16
        other = client.get("/training").get_data(as_text=True)
        payload = json.loads(re.search(r'id="page-data">(.*?)</script>',other,re.S)[1])
        self.assertEqual(payload["plan"]["history"],[])

    def test_round_robin_schedule(self):
        for count in (3, 8, 32):
            with self.subTest(players=count):
                players = list(range(1, count+1))
                games = make_schedule(players)
                self.assertEqual(len({tuple(sorted((w,b))) for _,w,b in games}), count*(count-1)//2)
                rounds = {round_number for round_number,_,_ in games}
                self.assertEqual(rounds, set(range(1, count+count%2)))
                for round_number in rounds:
                    seats = [p for r,w,b in games if r == round_number for p in (w,b)]
                    self.assertEqual(len(seats), 2*(count//2))
                    self.assertEqual(len(set(seats)), len(seats))
                    self.assertTrue(set(seats) <= set(players))

    def test_tournament_registration_and_standings(self):
        client = app.test_client()

        def sign_in(member):
            with client.session_transaction() as current:
                current["member"] = member
                current["token"] = "tournament-test"

        def post(path, **data):
            return client.post(path, data={"csrf":"tournament-test", **data})

        sign_in(1)
        created = post("/tournaments", title="Кубок клуба")
        self.assertEqual(created.status_code,303)
        base = created.location
        sign_in(4)
        self.assertEqual(post(base+"/join").status_code,303)
        self.assertEqual(post(base+"/withdraw").status_code,303)
        self.assertEqual(post(base+"/withdraw").status_code,303)
        for member in (1, 2, 2, 3):
            sign_in(member)
            self.assertEqual(post(base+"/join").status_code,303)
        self.assertEqual(post(base+"/start").status_code,403)
        sign_in(1)
        self.assertEqual(post(base+"/start").status_code,303)
        self.assertEqual(post(base+"/start").status_code,409)
        self.assertEqual(post(base+"/join").status_code,409)
        self.assertEqual(post(base+"/withdraw").status_code,409)
        event_id = int(base.rsplit("/",1)[-1])
        games = self.db.execute("""
            SELECT round,white_id,black_id FROM tournament_game WHERE tournament_id=%s
        """, (event_id,)).fetchall()
        self.assertEqual(len(games),3)
        for round_number,white,black in games:
            result = "1-0" if white == 1 else "0-1" if black == 1 else "1/2-1/2"
            self.assertEqual(post(base+"/result", round=round_number, white_id=white,
                                  black_id=black, result=result).status_code,303)
        points = self.db.execute("""
            SELECT visitor_id,points,place FROM tournament_standings
            WHERE tournament_id=%s ORDER BY visitor_id
        """, (event_id,)).fetchall()
        self.assertEqual(points, [(1,2,1),(2,0.5,2),(3,0.5,2)])
        self.assertEqual(client.get(base).status_code,200)
        listing = client.get("/tournaments").get_data(as_text=True)
        self.assertIn('"status": "finished"', listing)

    def test_progressive_formats(self):
        client = app.test_client()
        for fmt in ("swiss", "knockout", "double"):
            with self.subTest(format=fmt):
                with client.session_transaction() as state:
                    state.update(member=1, token="format-test")
                def post(path, **fields):
                    return client.post(path, data={"csrf": "format-test", **fields})
                base = post("/tournaments", title="Тест формата", format=fmt).location
                for member in (3, 2, 1):
                    with client.session_transaction() as state:
                        state["member"] = member
                    post(base+"/join")
                post(base+"/start")
                event_id = int(base.rsplit("/", 1)[1])
                def pending():
                    return self.db.execute("""
                        SELECT round, white_id, black_id FROM tournament_game
                        WHERE tournament_id=%s AND result IS NULL ORDER BY round
                    """, (event_id,)).fetchall()
                expected = 6 if fmt == "double" else 2
                for index in range(expected):
                    r, w, b = pending()[0]
                    fields = dict(round=r, white_id=w, black_id=b, result="1-0")
                    self.assertEqual(post(base+"/result", **fields).status_code, 303)
                    if index == 0 and fmt != "double":
                        self.assertEqual(post(base+"/result", **fields).status_code, 409)
                self.assertEqual(pending(), [])
                self.assertEqual(client.get(base).status_code, 200)
                if fmt == "swiss":
                    points = self.scalar("SELECT sum(points) FROM tournament_standings WHERE tournament_id=%s", (event_id,))
                    self.assertEqual(points, 4)

    def test_daily_training_discount(self):
        from unittest.mock import patch

        client = app.test_client()
        client.get("/training")
        with client.session_transaction() as current:
            current["member"] = 15
            csrf = current["token"]
        puzzle = ("sample", {"fen": "3r3k/8/8/4N3/8/8/8/4K3 w - - 0 1"}, ["e5f7"])
        with patch("training.fetch_puzzle", return_value=puzzle):
            daily = client.get("/training/daily").get_json()
        self.assertNotIn("solution",daily)
        self.assertFalse(client.post("/training/solve", data={
            "csrf":csrf, "day":daily["day"], "moves":"e5d7",
        }).get_json()["correct"])
        for _ in range(2):
            stats = client.post("/training/solve", data={
                "csrf":csrf, "day":daily["day"], "moves":"e5f7",
            }).get_json()
            self.assertEqual((stats["streak"],stats["discount"]),(1,2))
        data = {"csrf":csrf, "visitor_id":"1", "table_id":"6", "tariff_id":"1",
                "starts":self.start.isoformat(), "ends":self.end.isoformat(), "request_key":str(uuid4())}
        first = client.post("/action/hold", data=data)
        second = client.post("/action/hold", data=data)
        self.assertEqual(second.location,first.location)
        booking_id = int(first.location.rsplit("/",1)[-1])
        self.assertEqual(self.scalar("SELECT visitor_id,price FROM booking WHERE id=%s",(booking_id,)),15)
        self.assertEqual(self.scalar("SELECT price FROM booking WHERE id=%s",(booking_id,)),39200)

    def test_lichess_registration(self):
        from unittest.mock import patch
        from urllib.parse import parse_qs, urlsplit
        client = app.test_client()
        client.get("/profile")
        for attempt in range(2):
            with client.session_transaction() as current:
                csrf = current["token"]
            started = client.post("/login/lichess", data={"csrf": csrf})
            params = parse_qs(urlsplit(started.location).query)
            self.assertEqual(params["code_challenge_method"], ["S256"])
            profile = {"id": "clubtest", "username": "ClubTest",
                       "perfs": {"rapid": {"rating": 1800+attempt, "games": 8, "prov": True}}}
            with patch("lichess_login.api", side_effect=[{"access_token":"test"},profile]):
                response = client.get("/login/lichess/callback", query_string={"state":params["state"][0],"code":"test"}, follow_redirects=True)
            self.assertIn("ClubTest", response.get_data(as_text=True))
        with connect() as db:
            result=db.execute("SELECT count(*),max((ratings->'rapid'->>'rating')::int) FROM lichess_account WHERE subject='clubtest'").fetchone()
        self.assertEqual(result,(1,1801))
        self.assertEqual(client.get("/login/lichess/callback?state=wrong&code=x").status_code,400)

    def test_web_shift(self):
        client=app.test_client()
        app.testing=True
        for url in ("/","/bookings","/catalog/visitor","/catalog/tariff","/tables/1","/tables/2","/reserve"):
            self.assertEqual(client.get(url).status_code,200,url)
        from club import REPORTS
        for view in REPORTS:
            self.assertEqual(client.get("/reports",query_string={"view":view}).status_code,200)
        reserve=client.get("/reserve",query_string={"day":self.start.date()}).get_data(as_text=True)
        payload=json.loads(re.search(r'<script type="application/json" id="page-data">(.*?)</script>',reserve,re.S)[1])
        fields={"csrf":payload["csrf"],"starts":payload["s"],"ends":payload["e"],"request_key":payload["key"]}
        self.assertEqual(client.post("/action/add").status_code,403)
        response=client.post("/action/hold",data={**fields,"visitor_id":"15","table_id":"5","tariff_id":"1"})
        path=urlparse(response.location).path
        self.assertRegex(path,r'^/booking/\d+$')
        booking=path.split("/")[-1]
        common={"csrf":fields["csrf"],"booking_id":booking}
        event=str(uuid4())
        for cmd,args in [("pay",{"event_id":event,"kopecks":"40000"}),("cancel",{"reason":"Тест смены"}),("refund",{"event_id":event})]:
            page=client.post("/action/"+cmd,data={**common,**args},follow_redirects=True)
            result=json.loads(re.search(r'<script type="application/json" id="page-data">(.*?)</script>',page.get_data(as_text=True),re.S)[1])
            self.assertIn(["message","Изменения сохранены."],result["messages"])
        self.assertIsNotNone(result["payments"][0]["settled_at"])


if __name__=="__main__":
    import unittest
    unittest.main(verbosity=2)

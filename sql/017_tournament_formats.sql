SET search_path=club,public;
ALTER TABLE tournament ADD COLUMN format text NOT NULL DEFAULT 'single'
    CHECK (format IN ('single','double','swiss','knockout'));
DROP INDEX tournament_unique_pair;
CREATE UNIQUE INDEX tournament_round_pair ON tournament_game
    (tournament_id,round,least(white_id,black_id),greatest(white_id,black_id));

CREATE TABLE tournament_bye (
    tournament_id bigint NOT NULL,
    round integer NOT NULL CHECK (round > 0),
    visitor_id bigint NOT NULL,
    PRIMARY KEY (tournament_id,round),
    FOREIGN KEY (tournament_id,visitor_id) REFERENCES tournament_player
);

CREATE OR REPLACE VIEW tournament_standings AS
WITH results AS (
    SELECT tournament_id,round,white_id AS visitor_id,black_id AS opponent,
        CASE result WHEN '1-0' THEN 1 WHEN '0-1' THEN 0 ELSE 0.5 END AS score
    FROM tournament_game WHERE result IS NOT NULL
    UNION ALL
    SELECT tournament_id,round,black_id,white_id,
        CASE result WHEN '0-1' THEN 1 WHEN '1-0' THEN 0 ELSE 0.5 END
    FROM tournament_game WHERE result IS NOT NULL
    UNION ALL
    SELECT tournament_id,round,visitor_id,NULL, CASE WHEN format='swiss' THEN 1 ELSE 0 END
    FROM tournament_bye JOIN tournament ON id=tournament_id
), totals AS (
    SELECT p.tournament_id,p.visitor_id,count(opponent) AS played,
        count(*) FILTER (WHERE opponent IS NOT NULL AND score=1) AS wins,
        coalesce(sum(score),0) AS points,
        max(round) FILTER (WHERE opponent IS NULL OR score=1) AS advanced
    FROM tournament_player p LEFT JOIN results USING(tournament_id,visitor_id)
    GROUP BY p.tournament_id,p.visitor_id
), tiebreak AS (
    SELECT r.tournament_id,r.visitor_id,sum(o.points) AS buchholz,sum(o.points*r.score) AS sonneborn
    FROM results r JOIN totals o ON o.tournament_id=r.tournament_id AND o.visitor_id=r.opponent
    GROUP BY r.tournament_id,r.visitor_id
)
SELECT s.tournament_id,s.visitor_id,s.played,s.wins,s.points,
    rank() OVER (PARTITION BY s.tournament_id ORDER BY
        CASE WHEN format='knockout' THEN coalesce(advanced,0) END DESC,points DESC,
        CASE WHEN format='swiss' THEN coalesce(buchholz,0) END DESC,
        CASE WHEN format='swiss' THEN coalesce(sonneborn,0) END DESC,wins DESC) AS place,
    coalesce(buchholz,0) AS buchholz,coalesce(sonneborn,0) AS sonneborn
FROM totals s JOIN tournament ON id=s.tournament_id LEFT JOIN tiebreak USING(tournament_id,visitor_id);

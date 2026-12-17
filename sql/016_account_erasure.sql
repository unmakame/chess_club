SET search_path=club,public;

ALTER TABLE visitor ADD COLUMN erased_at timestamptz;

CREATE FUNCTION erase_account(member bigint) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path=club,pg_temp AS $$
BEGIN
    PERFORM 1 FROM visitor WHERE id=member AND erased_at IS NULL FOR UPDATE;
    IF NOT FOUND OR NOT (
        EXISTS(SELECT FROM club_account WHERE visitor_id=member) OR
        EXISTS(SELECT FROM lichess_account WHERE visitor_id=member)
    ) THEN
        RETURN false;
    END IF;

    DELETE FROM club_account WHERE visitor_id=member;
    DELETE FROM lichess_account WHERE visitor_id=member;
    DELETE FROM training_attempt WHERE visitor_id=member;
    DELETE FROM training_game_analysis WHERE visitor_id=member;
    DELETE FROM daily_puzzle_solve WHERE visitor_id=member;
    DELETE FROM player_rating WHERE visitor_id=member;

    IF EXISTS(SELECT FROM booking WHERE visitor_id=member)
       OR EXISTS(SELECT FROM coaching_lesson WHERE visitor_id=member)
       OR EXISTS(SELECT FROM tournament WHERE organizer_id=member)
       OR EXISTS(SELECT FROM tournament_player WHERE visitor_id=member) THEN
        UPDATE visitor SET name='Удалённый аккаунт',email=NULL,erased_at=now() WHERE id=member;
    ELSE
        DELETE FROM visitor WHERE id=member;
    END IF;
    RETURN true;
END $$;

import React, {useState} from "react";

const formats = {single:"Круговой",double:"Двухкруговой",swiss:"Швейцарский",knockout:"Олимпийский"};
const eventStates = {open:"Открыта запись",playing:"Идёт турнир",finished:"Завершён"};

function TournamentForm({csrf, action, children}) {
  return <form method="post" action={action} className="row tournament-form">
    <input type="hidden" name="csrf" value={csrf}/>
    {children}
  </form>;
}

function TournamentList({data}) {
  const [filter,setFilter] = useState("");
  const tournaments = data.tournaments.filter(event=>!filter || event.status===filter);
  return <>
    <h1>Турниры</h1>

    {data.signed_in ? <section>
      <h2>Создать турнир</h2>
      <TournamentForm csrf={data.csrf} action="/tournaments">
        <label>Название<input name="title" required minLength={3} maxLength={100}/></label>
        <label>Формат<select name="format">{Object.entries(formats).map(([id,name])=><option key={id} value={id}>{name}</option>)}</select></label>
        <button>Создать</button>
      </TournamentForm>
    </section> : <p><a href="/profile">Войдите в профиль</a>, чтобы создать турнир или записаться.</p>}
    <section>
      <div className="sectionhead"><h2>Турниры клуба</h2>
        <select aria-label="Состояние турнира" value={filter} onChange={event=>setFilter(event.target.value)}>
          <option value="">Все турниры</option>
          {Object.entries(eventStates).map(([key,label])=><option key={key} value={key}>{label}</option>)}
        </select>
      </div>
      {tournaments.length ? <ul className="tournament-list">{tournaments.map(event=><li key={event.id}>
        <a href={"/tournaments/"+event.id}>{event.title}</a>
        <small>{formats[event.format]} · {event.players} / 32 · {eventStates[event.status]}</small>
      </li>)}</ul> : <p>{filter ? "Турниров с таким состоянием нет." : "Турниров пока нет."}</p>}
    </section>
  </>;
}

const scores = {"1-0":"1–0", "0-1":"0–1", "1/2-1/2":"½–½"};

function TournamentRound({games, csrf, base, organizer, format}) {
  return <div className="scroll"><table>
    <thead><tr><th>Белые</th><th>Чёрные</th><th>Результат</th></tr></thead>
    <tbody>{games.map(game=><tr key={game.white_id+"-"+game.black_id}>
      <td>{game.white}</td><td>{game.black}</td>
      <td>{organizer ? <TournamentForm csrf={csrf} action={base+"/result"}>
        {["round","white_id","black_id"].map(key=><input key={key} type="hidden" name={key} value={game[key]}/>)}
        <select name="result" required defaultValue={game.result || ""} aria-label={"Результат: "+game.white+" — "+game.black}>
          <option value="" disabled>Выберите результат</option>
          {Object.entries(scores).filter(([key])=>format!=="knockout" || key!=="1/2-1/2").map(([key,label])=><option key={key} value={key}>{label}</option>)}
        </select>
        <button>Сохранить</button>
      </TournamentForm> : scores[game.result] || "Ожидается"}</td>
    </tr>)}</tbody>
  </table></div>;
}

export default function Tournaments({data}) {
  if (data.screen === "tournaments") return <TournamentList data={data}/>;

  const {event, players, games, organizer, signed_in, joined, csrf} = data;
  const base = "/tournaments/"+event.id;
  const rounds = new Map();
  for (const game of games) {
    if (!rounds.has(game.round)) rounds.set(game.round, []);
    rounds.get(game.round).push(game);
  }
  const played = games.filter(game=>game.result).length;
  const finished = games.length > 0 && played===games.length;
  return <>
    <a href="/tournaments">← Все турниры</a>
    <h1>{event.title}</h1>
    <p>{formats[event.format]} · {finished ? "Турнир завершён" : event.started_at ? "Турнир идёт" : "Регистрация открыта"} · {players.length} / 32 участников</p>
    {event.started_at ? null : <>
      {joined ? <TournamentForm csrf={csrf} action={base+"/withdraw"}>
        <span>Вы записаны.</span><button>Снять заявку</button>
      </TournamentForm> : signed_in ?
        <TournamentForm csrf={csrf} action={base+"/join"}><button>Записаться</button></TournamentForm> :
        <p><a href="/profile">Войдите в профиль</a>, чтобы записаться.</p>}
      {organizer && <TournamentForm csrf={csrf} action={base+"/start"}>
        <button disabled={players.length<2}>Начать турнир</button>
        <small>{players.length<2 ? "Нужно хотя бы два участника." : "После старта запись закроется."}</small>
      </TournamentForm>}
    </>}
    <section><div className="sectionhead"><h2>{event.started_at ? "Таблица результатов" : "Участники"}</h2>
      {games.length>0 && <small>Сыграно {played} из {games.length}</small>}</div>
      {players.length ? <div className="scroll"><table>
        <thead><tr>{event.started_at && <th>Место</th>}<th>Игрок</th>
          {event.started_at && <><th>Партий</th><th>Побед</th><th>Очки</th><th>Бухгольц</th><th>Зоннеборн — Бергер</th></>}</tr></thead>
        <tbody>{players.map(player=><tr key={player.visitor_id}>
          {event.started_at && <td>{player.place}</td>}<td>{player.name}</td>
          {event.started_at && <><td>{player.played}</td><td>{player.wins}</td><td>{Number(player.points).toLocaleString("ru-RU")}</td><td>{Number(player.buchholz)}</td><td>{Number(player.sonneborn)}</td></>}
        </tr>)}</tbody>
      </table></div> : <p>Пока никто не записался.</p>}
    </section>
    {[...rounds].map(([round, matches])=><section key={round}>
      <h2>Тур {round}</h2>
      {data.byes.filter(bye=>bye.round===round).map(bye=><p key={bye.round}>{bye.name} пропускает тур{event.format==="swiss" ? " (+1 очко)" : " и проходит дальше"}.</p>)}
      <TournamentRound format={event.format} games={matches} csrf={csrf} base={base} organizer={organizer && (["single","double"].includes(event.format) || round===games[games.length-1].round)}/>
    </section>)}
  </>;
}

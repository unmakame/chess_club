package com.unmakame.bbchess

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private enum class Tab(val title: String, val icon: String) {
    Hall("Зал","♜"), Book("Бронь","▦"), Train("Задачи","♞"), Play("Игра","♚"), Profile("Профиль","♙")
}

@Composable
private fun Field(label: String, value: String, password: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, change, singleLine = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
internal fun ClubScreen(server: String, saveServer: (String) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(if (server.isEmpty()) Tab.Train else Tab.Hall) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var address by rememberSaveable { mutableStateOf(server) }
    val api = remember(server) { ClubApi(server) }
    DisposableEffect(api) { onDispose { api.close() } }
    var game by remember { mutableStateOf<JsonObject?>(null) }
    var formError by remember { mutableStateOf("") }
    Scaffold(topBar = {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("bbchess", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { editing = true }) { Text("Сервер") }
        }
    }, bottomBar = {
        NavigationBar { Tab.entries.forEach { item ->
            NavigationBarItem(selected = tab == item, onClick = { tab = item },
                icon = { Text(item.icon) }, label = { Text(item.title, maxLines = 1) })
        } }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
            if (tab == Tab.Train) OfflineTraining(Modifier.fillMaxSize())
            else if (server.isEmpty()) Button(onClick = { editing = true }, modifier = Modifier.padding(16.dp)) {
                Text("Подключиться к клубу")
            } else key(tab) {
                OnlineScreen(tab, api, game, { game = it }, { tab = it })
            }
        }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text("Адрес клуба") },
        text = { Column { Field("https://…", address) { address = it }; if (formError.isNotEmpty()) Text(formError) } },
        confirmButton = { TextButton(onClick = {
            val origin = serverOrigin(address)
            if (origin == null) formError = "Введите HTTPS-адрес без пути." else {
                editing = false; saveServer(origin)
            }
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = { editing = false }) { Text("Отмена") } })
}

@Composable
private fun OnlineScreen(tab: Tab, api: ClubApi, savedGame: JsonObject?, saveGame: (JsonObject) -> Unit, go: (Tab) -> Unit) {
    var data by remember { mutableStateOf<JsonObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf("12:00") }
    var end by rememberSaveable { mutableStateOf("13:00") }
    var table by remember { mutableStateOf(0) }
    var tariff by remember { mutableStateOf(0) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var register by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        val result = when (tab) {
            Tab.Hall -> api.request("/")
            Tab.Profile -> api.request("/profile")
            Tab.Play -> savedGame ?: api.request("/mobile/game")
            Tab.Book -> api.request(if (day.isEmpty()) "/reserve" else "/reserve?day="+encode(day)+"&start="+encode(start)+"&end="+encode(end))
            Tab.Train -> return
        }
        data = result
        if (tab == Tab.Book) {
            day = result.string("day"); table = 0; tariff = result.rows("tariffs").firstOrNull()?.getInt("id") ?: 0
        }
    }
    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true; message = ""
        scope.launch {
            try { action() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.localizedMessage ?: "Нет связи с клубом." }
            finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { run { load() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tab.title, style = MaterialTheme.typography.headlineSmall)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotEmpty()) Text(message)
        val body = data
        if (body == null) {
            if (!busy) Button(onClick = { run { load() } }) { Text("Повторить") }
            return@Column
        }
        when (tab) {
            Tab.Hall -> {
                Button(onClick = { go(Tab.Book) }) { Text("Забронировать стол") }
                body.rows("tables").forEach { row ->
                    val state = when { !row.flag("active") -> "На обслуживании"; row.flag("busy") -> "Занят"; else -> "Свободен" }
                    ListItem(headlineContent = { Text(row.string("code")) }, trailingContent = { Text(state) })
                }
            }
            Tab.Profile -> {
                if (body.string("name").isEmpty()) {
                    if (register) Field("Имя", name) { name = it }
                    Field("Почта", email) { email = it }
                    Field("Пароль", password, true) { password = it }
                    Button(enabled = !busy, onClick = { run {
                        api.request(if (register) "/account/register" else "/account/login",
                            mapOf("name" to name,"email" to email,"password" to password))
                        password = ""; load()
                    } }) { Text(if (register) "Создать аккаунт" else "Войти") }
                    TextButton(onClick = { register = !register }) { Text(if (register) "Уже есть аккаунт" else "Регистрация") }
                } else {
                    Text(body.string("name"))
                    Button(enabled = !busy, onClick = { run { api.request("/profile/logout", emptyMap()); load() } }) { Text("Выйти") }
                    var confirm by remember { mutableStateOf(false) }
                    TextButton(onClick = { confirm = true }) { Text("Удалить аккаунт") }
                    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Удалить аккаунт окончательно?") },
                        confirmButton = { TextButton(onClick = { confirm = false; run {
                            api.request("/account/delete", mapOf("confirmation" to "удалить")); load()
                        } }) { Text("Удалить") } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } })
                }
            }
            Tab.Book -> {
                Field("Дата · ГГГГ-ММ-ДД", day) { day = it }
                Field("Начало · МСК", start) { start = it }; Field("Окончание · МСК", end) { end = it }
                Button(enabled = !busy, onClick = { run { load() } }) { Text("Найти столы") }
                if (day == body.string("day") && start == body.string("start") && end == body.string("end")) {
                    Text(body.string("interval_error").ifEmpty { if (body.rows("available").isEmpty()) "Свободных столов нет" else "Свободные столы" })
                    Options(body.rows("available"), "code", table) { table = it }
                    Options(body.rows("tariffs"), "name", tariff) { tariff = it }
                    Button(enabled = !busy && table > 0 && tariff > 0, onClick = { run {
                        val result = api.request("/action/hold", mapOf("table_id" to table.toString(),"tariff_id" to tariff.toString(),
                            "starts" to body.string("s"),"ends" to body.string("e"),"request_key" to body.string("key")))
                        message = "Бронь № " + result.string("location").substringAfterLast('/')
                        load()
                    } }) { Text("Забронировать") }
                }
            }
            Tab.Play -> {
                val legal = body.strings("legal")
                Text(body.string("status"))
                MoveBoard(body.string("fen"), legal, !busy) { move ->
                    run {
                        val history = (body.string("moves") + " " + move).trim()
                        val next = api.request("/mobile/game", mapOf("moves" to history))
                        saveGame(next); data = next
                    }
                }
                TextButton(enabled = !busy, onClick = { run { val next = api.request("/mobile/game"); saveGame(next); data = next } }) { Text("Новая партия") }
            }
            Tab.Train -> Unit
        }
    }
}

@Composable
private fun Options(rows: List<JsonObject>, label: String, selected: Int, select: (Int) -> Unit) {
    if (rows.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(rows.firstOrNull { it.getInt("id") == selected }?.string(label) ?: "Выбрать стол")
        }
        DropdownMenu(expanded, { expanded = false }) {
            rows.forEach { row -> DropdownMenuItem(text = { Text(row.string(label)) },
                onClick = { select(row.getInt("id")); expanded = false }) }
        }
    }
}

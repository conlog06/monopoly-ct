# Monopoly – CrafterTeam

Monopoly als Spielmodus für das CrafterTeam-Netzwerk (Paper 26.3, Java 21+).
Begehbares 37×37-Brett mit hüpfenden Figuren, Häusern und Hotels als Display-Entities, gesteuert über Hotbar und GUIs.

## Features

- **Physisches Brett**: eigene Maps (Stadt, Klassik) oder ein automatisch gebautes Brett. Farbleisten, Besitzer-Reihe in Spielerfarbe, Gefängniszelle, Würfel-Podest mit Animation, Schilder über jedem Feld.
- **4 Modi** (Abstimmung im Wartebereich oder fest pro Brett):
  - **Klassisch** – echte Regeln, bis einer übrig ist (Zeitlimit optional)
  - **Speed** – kurze Züge, Speed-Würfel (+1–3, Mr. Monopoly, Bus), Startstraßen, Runden-/Zeitlimit → größtes Vermögen gewinnt
  - **Teams** – Teams à 2 mit gemeinsamem Konto und Besitz, keine Miete im eigenen Team
  - **Chaos** – jede Runde ein Chaos-Ereignis, alle 2 Runden ein Minigame um Geld, Frei-Parken-Topf, doppeltes Los
- **Komplette Regeln**: Kaufen, Versteigern, Miete (Farbgruppe ×2, Häuser, Hotels, Bahnhöfe, Werke), gleichmäßiges Bauen mit Bank-Vorrat, Hypotheken, Gefängnis (Pasch, Zahlen, Karte), Ereignis-/Gemeinschaftskarten, Handel (Straßen + Geld), Schulden & Bankrott.
- **Minigames (Chaos)**: Reaktion, Kopfrechnen, Feld-Sprint (echt übers Brett rennen), Klick-Marathon, Geheimzahl.
- **Reconnect**: Wer die Verbindung verliert, kann zurückkommen – bis dahin laufen seine Züge automatisch.

## Extras

- **Erfolge & Titel**: 17 Erfolge (z. B. Schlossallee-Baron, Hotelkönig, Pleitegeier) mit Coins; freigeschaltete Titel erscheinen im Chat und in der Tab-Liste (`/mono profil`)
- **Wochenaufgaben**: jeden Montag 3 neue Aufgaben mit Coin-Belohnung (`/mono aufgaben`)
- **Coin-Shop**: Figuren, Würfelfarben und Sieges-Effekte für Netzwerk-Coins (`/mono shop`)
- **Hausregeln** per Abstimmung: Frei-Parken-Topf, doppeltes Los, keine Miete aus dem Knast, keine Auktionen, reicher Start, freies Bauen
- **Modus Mega**: Speed-Würfel, mehr Startgeld, Wolkenkratzer nach dem Hotel
- **Eigene Karten** und **Quiz-Fragen** in der `config.yml`
- **Minigames** (Chaos): Reaktion, Kopfrechnen, Feld-Sprint, Klick-Marathon, Geheimzahl, Spleef, Quiz
- **Spielstand**: wird beim Server-Stopp gespeichert und danach fortgesetzt; `/mono pause` per Mehrheit
- **Private Runden**: `/mono private` → Code für Freunde (`/mono join <Code>`)
- **Bestenlisten-Hologramme** im Wartebereich (gesamt + diese Woche)
- **Kamera folgt Figur** (Profil-Einstellung), Häuser mit Dach, Sounds für Miete, Gefängnis und Hotels
- **Bots** nur Solo, per Abstimmung oder per Admin
- **Bankkredit** im Besitz-Menü: bis 500 leihen, 20 % Zinsen, nach 5 Runden automatisch abgebucht (`money.loan`)
- **Zuschauer-Wetten**: Zuschauer und Ausgeschiedene setzen bis Runde 3 Netzwerk-Coins auf den Sieger, richtige Tipps teilen den Topf (mind. 1,5×) (`betting`)
- **Bots machen Angebote**: fehlt einem Bot genau eine Straße zur Farbgruppe, bietet er dem Besitzer Geld dafür
- **Auszeichnungen am Spielende**: Mietkönig, Großzahler, Bauherr, Einkaufsbummel, Minigame-Ass + persönliche Bilanz
- **Bot-Vertretung**: wer AFK ist oder rausfliegt, wird von einem Bot vertreten, bis er wieder etwas tut (`players.afk-bot`)
- **Mietfreiheit im Handel**: bis zu 5 Runden „keine Miete“ anbieten oder fordern (Uhr-Items im Handelsmenü)
- **Hausregel Schnellbahn**: auf einem Bahnhof gelandet → für 50 zu einem anderen Bahnhof fahren (`RAIL_TRAVEL`)
- **Glücksrad** im Chaos-Modus statt mancher Karte (`modes.CHAOS.wheel-chance`)
- **Neue Minigames**: TNT-Run, Wortsalat, Schätzfrage
- **Ranked**: ELO je Quartal, Stufen Bronze → Monopol-König, `/mono rang`, `/mono rangliste`, Coins zum Saisonende (`ranked`)
- **Kosmetik**: Häuser-Skins (Holz, Quarz, Eis, Nether, Gold) und Lauf-Spuren im Coin-Shop
- **Vermögensverlauf** am Spielende als Karte in der Hotbar
- **Zuschauer-Kamera**: Enderauge → folgt dem Spieler am Zug, Schleichen beendet
- **Winter-Event** (Dez–Feb): Schnee über dem Brett, Weihnachtskarten, Winter-Figuren (`events.winter`)

## Maps

Pro Arena wird ein Brett aus `boards` in der `config.yml` genutzt:

| Name | Brett | Welt ablegen als |
| --- | --- | --- |
| `stadt` | großes Brett mit Bauten auf jedem Feld (MC 1.21.11) | `plugins/Monopoly/maps/stadt.zip` |
| `klassik` | flaches klassisches Brett mit Logo (MC 1.19.2) | `plugins/Monopoly/maps/klassik.zip` |
| `generated` | automatisch gebautes Standard-Brett | – |

Zip oder Ordner, egal wie verschachtelt – das Plugin sucht den `region`-Ordner. Jede Arena bekommt eine eigene Kopie (`mono_<arena>`), neu kopiert wird nur, wenn sich die Map ändert. Datapacks der Map werden nicht übernommen, Command-Blöcke im Brett werden geleert. Die Feld-Koordinaten stehen in `maps/<name>.yml` – für eigene Maps einfach eine neue Datei nach dem gleichen Muster anlegen.

## Netzwerk-Anbindung

Gleiche Mechanik wie HideAndSeek:

| Was | Wie |
| --- | --- |
| Server-Status / Lobby-NPC | LobbySystem-GameAPI (`setState`), sonst `ls_servers`-Heartbeat |
| Lobby-Auswahl der Bretter | `ls_game_lobbies` (Brett, Modus, Spieler, Status) |
| Join aus der Lobby | `ls_game_joins` → richtiges Brett |
| Party-Join | `ls_party_members` (BungeeSystem) → gleiches Brett, im Teams-Modus gleiches Team |
| Coins | CoinAPI des LobbySystems → `ls_players.coins` → lokal |
| Lobby-Stats & XP | GameAPI `addStats`/`addXp` (game `monopoly`) |
| Eigene Stats | MySQL `mono_stats`, sonst `stats.yml` |
| Ränge | LuckPerms → `LobbySystem/ranks.json` → Standard-Ränge; Tab-Liste, Nametags und Chat mit Prefix + BungeeSystem-Clantag |
| Zur Lobby | BungeeCord `Connect` auf `network.lobby-server` |

## Befehle

| Befehl | Recht |
| --- | --- |
| `/mono join [Brett]`, `leave`, `spectate <Brett>`, `list`, `stats [Spieler]`, `top [Statistik]` | – |
| `/mono start [Brett]` – Countdown auf 10 s | `monopoly.vipstart` |
| `/mono stop`, `mode <Brett> <Modus/VOTE>`, `rebuild`, `reload`, `tp`, `info` | `monopoly.admin` |

## Build

```
mvn package
```

GitHub Actions baut bei jedem Push und veröffentlicht auf `main` automatisch ein Release mit der JAR.

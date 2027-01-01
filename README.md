# Schulweg-Roulette

Every morning the same question: U6 from Michelbeuern or 40/41 to Währinger Straße? And will the 59A at Arbeitergasse wait for me (it won't)? So I built something that checks it for me with live Wiener Linien data.

**Live:** https://schulweg-roulette.onrender.com

Add `?demo` to the address (https://schulweg-roulette.onrender.com/?demo) to see the on-time check and a disruption with sample data. The real on-time check only runs on school mornings from 06:00 to 08:00. From 08:00 to 20:00 the dashboard shows the way home, and outside the check it says when the next one is, or that it's the weekend or the holidays. In demo mode the way-to-school card stays visible below the way home.

What it does:

- plans my way to school (Währing → HTL Spengergasse) with the real departures, leg by leg, and picks the faster route
- tells me on school mornings if I'll make it by 08:00 and how long I can still stay in bed
- after 08:00 it switches to the way home: when I'd be home with each of the next connections, and which of my four routes home is fastest
- shows Wiener Linien disruptions for my lines, or a green "no disruptions" line
- knows the Viennese school holidays: no on-time check and no delay logging then
- station display for the stops around school, including the S-Bahn at Matzleinsdorfer Platz
- logs every delayed trip on school days and ranks the lines by average delay → "worst line of the week" (or of the month)
- a heatmap of when my lines are late, by weekday and hour
- iPhone widget (Scriptable) and an Android widget

Planned:

- route record: how often each of my routes really was the fastest
- departures for every stop in Vienna: search for any stop and see its live departures, not just the ones on my way to school

![Dashboard](docs/dashboard.png)

![Worst line of the week](docs/worst-line.png)

```
.
├── pom.xml, Dockerfile          Spring Boot 3.5 / Java 21 backend
├── src/main/resources/static/   web dashboard (index.html)
├── ios-widget/                  Scriptable script
└── android-widget/              AppWidgetProvider + resources
```

## Features

### Route planner

Checks both ways to school leg by leg against the live departures and picks the one that gets me there first: U6 from Michelbeuern, or 40/41 to Währinger Straße and the U6 from there. It shows each step with its clock time, when to leave and when I'd arrive, and warns about delays of +2 min or more on the way. Details in [Route model](#route-model).

### Will I make it by 08:00?

On school mornings from 06:00 until 08:00 the dashboard says whether the recommended connection gets me to school on time, how many minutes I have to spare and the latest time I can still leave. Green when there's time, amber with less than 3 minutes to spare, red when I'd be late. The school start and when the check starts are settings (`TRANSIT_SCHOOL_START`, `TRANSIT_ONTIME_CHECK_FROM`).

There's no check on weekends and in the school holidays. Whenever there's nothing to check, a grey line says when the next check is, or that it's the weekend or the holidays.

### Way home

From 08:00, when being on time doesn't matter anymore, until 20:00 the dashboard plans the trip home instead of the trip to school. It shows the fastest connection leg by leg, when to leave school, when I'd be home and how long it takes. Below that, the next few connections home, each with its lines, arrival time and minutes on the way. Connections that leave later but don't get me home any later are skipped.

Like on the way to school, it compares my routes home: the U6 to Michelbeuern, the U6 to Währinger Straße and the 40/41/42 from there, the U4 to Spittelau and the U6 back, the way I sometimes go with friends, and the 1 from Matzleinsdorfer Platz all the way to Schottentor and the 40/41/42 from there. The U4 one is usually the slowest, but now I can see by how much. The dashboard shows the two fastest routes; the other two are one click away. The switch time is a setting (`TRANSIT_HOME_MODE_UNTIL`). Details in [Route model](#route-model).

### Disruptions

Wiener Linien service notices ("Störungen") for my lines (U6, 40, 41, 6, 18, 1, 59A) appear at the top of the dashboard. Click one to read the full text. They're fetched at most once a minute. The lines are a setting (`TRANSIT_DISRUPTION_LINES`).

When nothing is disrupted, a green line says so. If the notices can't be loaded, the line stays away, so "couldn't check" never looks like "all clear".

### Around HTL Spengergasse

A station display for every stop near school, including the S-Bahn at Matzleinsdorfer Platz: the next departures per line and direction for the coming hour, filterable by bus, tram and train. The stops are listed in [Tracked stops](#tracked-stops).

### Worst line of the week

On school days the app checks every tracked line every 3 minutes and logs each trip that's at least a minute late. The dashboard ranks the lines by their average delay over the last 7 days, with a chart, the number of delayed trips and the worst single delay. Switch to 30 days for the worst line of the month. Records older than 30 days are deleted.

### When my lines are late

The second tab of the statistics card is a heatmap from the same delay log: weekdays down, hours 06–18 across, each cell the average delay of the delayed trips planned in that hour. Lighter red means later. It covers all my lines (`TRANSIT_DISRUPTION_LINES`) or one of them, over the last 7 or 30 days. Above it, the worst and the mildest hour (only hours with at least 3 delayed trips count). Hover or tab to a cell for the numbers, or show the whole thing as a table.

### School holidays

The Viennese school holidays are set as date ranges (`TRANSIT_SCHOOL_HOLIDAYS`). On those days, like on weekends, no delays are logged, so the leaderboard only counts real school days and the database can sleep. The on-time check is off then too.

### Widgets

iPhone (Scriptable) and Android home-screen widgets with the recommended route, the next departures and the worst line of the week. They keep working offline with the last data. Setup in [iOS widget](#ios-widget-scriptable) and [Android widget](#android-widget).

## Tracked stops

Stop IDs are RBL numbers from the Wiener Linien OGD stop list. They were checked against the live monitor API.

**Commute.** These stops drive the route recommendation, the commute board and the widgets.

| RBL  | Stop                          | Lines   | Direction                |
|------|-------------------------------|---------|--------------------------|
| 4605 | Michelbeuern-AKH              | U6      | Siebenhirten             |
| 146  | Martinstraße                  | 40/41   | Schottentor              |
| 4604 | Währinger Straße-Volksoper    | U6      | Siebenhirten             |
| 396  | Gumpendorfer Straße U         | 6/18/1  | Geiereckstraße / Stadion |
| 1696 | Arbeitergasse, Gürtel         | 59A     | Oper                     |

**Around HTL Spengergasse.** These stops appear in the dashboard's station display, one card per stop.

| RBL                 | Stop                                   | Lines                        |
|---------------------|----------------------------------------|------------------------------|
| 3150, 5410          | Spengergasse                           | 12A, 14A                     |
| 755, 769, 3139, 7343 | Fendigasse                            | 12A, 14A                     |
| 754, 770, 1687, 1698 | Reinprechtsdorfer Str. / Arbeitergasse | 12A, 14A, 59A               |
| 398                 | Arbeitergasse, Gürtel                  | 6, 18                        |
| 400, 426, 851, 756, 768 | Matzleinsdorfer Platz              | 1, 6, 18, 62, Badner Bahn, 14A |
| ÖBB 1290501         | Matzleinsdorfer Platz (S-Bahn)         | S-Bahn (S1, S80, …), REX, CJX |

12A doesn't run in the evening, so its rows only show up during the day.

**Way home.** These stops are only used for the way home, each in the direction home. They don't show up in the station display, except the ones that are near school anyway.

| RBL        | Stop                                   | Lines        | Direction                 |
|------------|----------------------------------------|--------------|---------------------------|
| 1687       | Reinprechtsdorfer Str. / Arbeitergasse | 59A          | Bhf. Meidling             |
| 428        | Arbeitergasse, Gürtel                  | 6/18         | Burggasse, Stadthalle     |
| 426, 851   | Matzleinsdorfer Platz                  | 6, 18        | Burggasse, Stadthalle     |
| 4618       | Gumpendorfer Straße                    | U6           | Floridsdorf               |
| 189, 1336  | Währinger Straße, Volksoper            | 40/41, 42    | Herbeckstraße, Antonigasse |
| 4417       | Pilgramgasse                           | U4           | Heiligenstadt             |
| 4651       | Spittelau                              | U6           | Siebenhirten              |
| 400, 426   | Matzleinsdorfer Platz                  | 1            | Prater Hauptallee         |
| 1212       | Schottentor                            | 40/41/42     | Herbeckstraße, Antonigasse |

**S-Bahn data.** S-Bahn and regional trains aren't in the Wiener Linien feed. They come from ÖBB's station board (`fahrplan.oebb.at/bin/stboard.exe`), the same data behind ÖBB's Scotty timetable app.
- The endpoint is public but undocumented, so it could change without notice.
- If it fails, the trains are skipped and everything else keeps working.
- To turn it off, set `TRANSIT_OEBB_STATION=`.

**Changing the stops.** Use `TRANSIT_COMMUTE_STOPS`, `TRANSIT_SCHOOL_STOPS` and `TRANSIT_HOME_STOPS`. The school list order is the card order.
To look up an ID, search for the stop in [wienerlinien-ogd-haltepunkte.csv](https://www.wienerlinien.at/ogd_realtime/doku/ogd/wienerlinien-ogd-haltepunkte.csv). The `StopID` column is the RBL number.

## Route model

The planner checks your commute leg by leg against live departures. At every change it takes the first departure you can still reach. If you would miss the connection by a minute, the next one shows up in the total.

| Route | Legs |
|-------|------|
| A | walk → **U6** Michelbeuern → Gumpendorfer Str. → **6/18/1** → **59A** at Arbeitergasse → Reinprechtsdorfer Str. → walk |
| B | walk → **40/41** Martinstraße → **U6** Währinger Str. → Gumpendorfer Str. → then the same as A |

Both routes can also stay on the tram to Matzleinsdorfer Platz and walk from there. The planner does that whenever it's faster than waiting for the 59A.

`/api/summary` returns:
- both totals
- each route's chain, for example `U6 → 18 → 59A`
- the recommended steps with clock times
- when to leave and when you'd arrive
- warnings for delays of +2 min or more on the recommended connection

**Way home.** After school the planner works the same way in the other direction (`HomePlanner.java`):

| Route | Legs |
|-------|------|
| A | walk → **59A** Reinprechtsdorfer Str. → Arbeitergasse → **6/18** → Gumpendorfer Str. → **U6** → Michelbeuern → walk |
| B | the same up to the U6 → Währinger Str. → **40/41** → Martinstraße or **42** → Johann-Nepomuk-Vogl-Platz → walk |
| C | walk → **U4** Pilgramgasse → Spittelau → **U6** → Michelbeuern → walk, or Währinger Str. and the tram like B |
| D | walk → Matzleinsdorfer Platz → **1** → Schottentor → **40/41/42** like B → walk |

A and B can also start with a walk to Matzleinsdorfer Platz and the 6/18 from there, whenever that reaches the U6 sooner than the 59A. C gets off at Währinger Straße for the tram only when that's faster than walking from Michelbeuern.

`wayHome` in `/api/summary` has:
- the fastest connection with its steps
- when to leave school, when I'd be home and the minutes on the way
- all four routes with their totals
- the next 5 connections home

It's `null` from 20:00 until school starts the next morning.

**Ride times** are constants in `CommutePlanner.java`. They were measured from the Wiener Linien timetable and rounded up:
- U6 Michelbeuern → Gumpendorfer Str.: 9 min
- 6/18 Gumpendorfer Str. → Arbeitergasse: 4 min
- 6/18 Gumpendorfer Str. → Matzleinsdorfer Platz: 8 min
- 59A Arbeitergasse → Reinprechtsdorfer Str.: 3 min

On the way home (`HomePlanner.java`), from the Wiener Linien GTFS timetable:
- 59A Reinprechtsdorfer Str. → Arbeitergasse: 4 min
- 6/18 Arbeitergasse → Gumpendorfer Str.: 4 min, from Matzleinsdorfer Platz: 8 min
- U6 Gumpendorfer Str. → Michelbeuern: 9 min, → Währinger Str.: 11 min
- 40/41 Währinger Str. → Martinstraße: 3 min, 42 → Johann-Nepomuk-Vogl-Platz: 4 min
- U4 Pilgramgasse → Spittelau: 13 min
- U6 Spittelau → Währinger Str.: 3 min, → Michelbeuern: 5 min
- 1 Matzleinsdorfer Platz → Schottentor: 21 min
- 40/41 Schottentor → Martinstraße: 10 min, 42 → Johann-Nepomuk-Vogl-Platz: 11 min

**Walking times** are personal, so they're settings:

| Property / env var | Default | |
|---|---|---|
| `transit.walk.home-to-michelbeuern` / `TRANSIT_WALK_HOME_TO_MICHELBEUERN` | 10 | example value |
| `transit.walk.home-to-martinstrasse` / `TRANSIT_WALK_HOME_TO_MARTINSTRASSE` | 10 | example value |
| `transit.walk.home-to-vogl-platz` / `TRANSIT_WALK_HOME_TO_VOGL_PLATZ` | 10 | example value; way home only, from the 42 |
| `transit.walk.reinprechtsdorfer-to-school` / `TRANSIT_WALK_REINPRECHTSDORFER_TO_SCHOOL` | 6 | |
| `transit.walk.matzleinsdorf-to-school` / `TRANSIT_WALK_MATZLEINSDORF_TO_SCHOOL` | 10 | |
| `transit.walk.school-to-pilgramgasse` / `TRANSIT_WALK_SCHOOL_TO_PILGRAMGASSE` | 10 | way home only |

Set your own times as environment variables on the server. Locally they can go into `.env`, there with the property name, e.g. `transit.walk.home-to-michelbeuern=10`.

The way home uses the same walking times the other way round.

On a tie, the 59A wins over Matzleinsdorfer Platz and Route A wins over Route B.

## Run locally

Requires JDK 21 and Maven 3.9+. Without database env vars, the app uses an in-memory H2 database.

```bash
mvn spring-boot:run          # http://localhost:8080
mvn test                     # parser, route logic, upsert/leaderboard, API
```

With Docker:

```bash
docker build -t schulweg-roulette .
docker run -p 8080:8080 schulweg-roulette
```

## API

`GET /api/summary` (CORS `*`)

```json
{
  "recommendedRoute": {
    "recommended": "Michelbeuern U6 → 18 → 59A (~35 min)",
    "directU6Minutes": 35,
    "via4041Minutes": 38,
    "directU6Route": "U6 → 18 → 59A",
    "via4041Route": "41 → U6 → 6 to Matzleinsdorfer Pl.",
    "tram618Delay": 1,
    "leaveInMinutes": 0,
    "arrivalTime": "07:55",
    "steps": [
      { "line": "U6",  "towards": "Siebenhirten", "stop": "Michelbeuern - AKH", "departsIn": 10, "time": "07:30", "delayMinutes": 0 },
      { "line": "18",  "towards": "Stadion U", "stop": "Gumpendorfer Straße U", "departsIn": 22, "time": "07:42", "delayMinutes": 1 },
      { "line": "59A", "towards": "Oper, Karlsplatz U", "stop": "Arbeitergasse, Gürtel", "departsIn": 28, "time": "07:48", "delayMinutes": 0 }
    ],
    "warnings": [],
    "onTime": { "schoolStart": "08:00", "makesIt": true, "spareMinutes": 5, "latestLeaveInMinutes": 0, "latestLeaveTime": "07:20" }
  },
  "wayHome": {
    "recommended": "59A → 6 → U6 to Michelbeuern (~40 min)",
    "leaveInMinutes": 2,
    "leaveTime": "16:38",
    "arrivalTime": "17:16",
    "minutes": 40,
    "travelMinutes": 38,
    "steps": [
      { "line": "59A", "towards": "Bhf. Meidling S U", "stop": "Reinprechtsdorfer Straße / Arbeitergasse", "departsIn": 8, "time": "16:44", "delayMinutes": 0 },
      { "line": "6",   "towards": "Burggasse, Stadthalle U", "stop": "Arbeitergasse, Gürtel", "departsIn": 15, "time": "16:51", "delayMinutes": 0 },
      { "line": "U6",  "towards": "Floridsdorf", "stop": "Gumpendorfer Straße", "departsIn": 21, "time": "16:57", "delayMinutes": 0 }
    ],
    "routes": [
      { "name": "U6 Michelbeuern", "via": "59A → 6 → U6 to Michelbeuern", "minutes": 40, "arrivalTime": "17:16" },
      { "name": "U6 → 40/41/42", "via": "59A → 6 → U6 → 42", "minutes": 42, "arrivalTime": "17:18" },
      { "name": "U4 Spittelau", "via": "U4 → U6 → 42", "minutes": 42, "arrivalTime": "17:18" },
      { "name": "1 → 40/41/42", "via": "1 → 41", "minutes": 51, "arrivalTime": "17:27" }
    ],
    "nextConnections": [
      { "route": "U6 Michelbeuern", "via": "59A → 6 → U6 to Michelbeuern", "lines": ["59A", "6", "U6"],
        "leaveInMinutes": 2, "leaveTime": "16:38", "arrivalTime": "17:16", "minutes": 38 }
    ],
    "warnings": [],
    "untilTime": "20:00"
  },
  "worstLineOfWeek": "59A (+4.2m avg)",
  "leaderboard": [
    { "line": "59A", "avgDelay": 4.2, "delayedTrips": 37, "worstSingleDelay": 11 }
  ],
  "departures": [
    { "line": "U6", "towards": "Siebenhirten", "stop": "Michelbeuern - AKH", "stopId": 4605,
      "countdown": 2, "delayMinutes": 1, "plannedTime": "2026-12-08T15:35:30+01:00" }
  ],
  "nearSchool": [
    { "stop": "Fendigasse",
      "rows": [ { "line": "14A", "towards": "Reumannplatz U", "countdowns": [5, 17, 32], "delayMinutes": 0 } ] },
    { "stop": "Matzleinsdorfer Platz (S-Bahn)",
      "rows": [ { "line": "S80", "towards": "Wien Aspern Nord", "countdowns": [7, 37], "delayMinutes": 1 } ] }
  ],
  "disruptions": [
    { "title": "U6: Polizeieinsatz", "description": "Die U6 fährt nur zwischen Floridsdorf und Westbahnhof.",
      "lines": ["U6"], "since": "2026-12-09T07:02:00+01:00" }
  ],
  "disruptionLines": ["U6", "40", "41", "6", "18", "1", "59A"],
  "school": { "schoolDay": true, "offReason": null, "holidaysUntil": null,
              "checkFrom": "06:00", "schoolStart": "08:00", "beforeCheck": false, "beforeStart": false,
              "nextSchoolDay": "2026-12-09" },
  "liveDataAvailable": true,
  "updatedAt": "2026-12-08T14:43:07Z"
}
```

- `departures` lists the commute stops for the next 25 minutes. The widgets use this.
- `wayHome` is filled from school start until 20:00, otherwise `null`. Its `minutes` count from now, waiting at school included; `travelMinutes` and each connection's `minutes` count from leaving school.
- `nearSchool` groups the school-area stops by name for the next hour: one row per line and direction, with up to 3 countdowns.
- `disruptions` is `null` when the Wiener Linien traffic info can't be reached (unknown, not "all clear").
- `school.offReason` is `weekend` or `holidays` on days without school. `school.beforeCheck` is true on a school day before the on-time check starts.
- `GET /api/stats?days=30&line=59A` returns the leaderboard for the last 1 to 30 days (7 by default), plus the heatmap: `heatmap` is a list of `{ "weekday": 1, "hour": 7, "avgDelay": 3.4, "delayedTrips": 12 }` (weekday 1 = Monday) for `line`, or for all of `myLines` without it.
- `GET /api/health` returns `{"status":"ok"}` without calling Wiener Linien. Use it for keep-alive pings.
- Live data is cached for 20 s, so any number of open dashboards cost one request per upstream API.
- If the Wiener Linien API is down, `/api/summary` still returns 200 with `liveDataAvailable: false` and the leaderboard.
- Delay records older than 30 days are purged on weekdays at 06:00.
- Collection only runs Mon–Fri 06:00–19:00 and not in the school holidays (`TRANSIT_COLLECTOR_CRON`, a Spring cron in Vienna time). Idle database connections close after a minute. Together that lets Neon's free compute scale to zero at night and on weekends. That's about 290 hours a month, well inside the free plan's 100 CU-hours (400 hours at 0.25 CU). Live departures on the dashboard work around the clock either way.

## Configuration

| Env var          | Default                   | Notes                                     |
|------------------|---------------------------|-------------------------------------------|
| `PORT`           | `8080`                    | set automatically by Koyeb/Render         |
| `DATABASE_URL`   | `jdbc:h2:mem:transitdb`   | `postgresql://…` or `jdbc:postgresql://…` |
| `DB_USER`        | `sa`                      | only for JDBC URLs without credentials    |
| `DB_PASSWORD`    | *(empty)*                 | only for JDBC URLs without credentials    |
| `TRANSIT_COMMUTE_STOPS` | `4605,146,4604,396,1696` | RBL numbers                         |
| `TRANSIT_SCHOOL_STOPS`  | see `application.properties` | RBL numbers, in display order   |
| `TRANSIT_OEBB_STATION`  | `1290501`          | ÖBB station ID; empty = no trains         |
| `TRANSIT_ONTIME_CHECK_FROM` | `06:00`        | the "will I make it?" check starts then   |
| `TRANSIT_SCHOOL_START`  | `08:00`            | for the "will I make it?" check; the way home starts then |
| `TRANSIT_HOME_MODE_UNTIL` | `20:00`          | the way home shows until this time        |
| `TRANSIT_HOME_STOPS`    | see `application.properties` | RBL numbers for the way home    |
| `TRANSIT_SCHOOL_HOLIDAYS` | see `application.properties` | `from..to` ranges, no delay logging then |
| `TRANSIT_DISRUPTION_LINES` | `U6,40,41,6,18,1,59A` | lines whose disruptions are shown  |

The schema is created and updated automatically (`ddl-auto=update`).

### Neon PostgreSQL

1. Create a project on [neon.tech](https://neon.tech). Pick the Frankfurt region; it's closest to Vienna.
2. Paste Neon's connection string as is. The app turns it into a JDBC URL and takes the user and password from it:

   ```
   DATABASE_URL=postgresql://user:pass@ep-xyz-pooler.eu-central-1.aws.neon.tech/neondb?sslmode=require
   ```

**Locally**, the app reads a `.env` file in the project folder. Real environment variables always win over it. The [Neon CLI](https://neon.com/docs/cli) writes that file for you:

```
npm i -g neon
neon login
neon init --project-id <project-id> --org-id <org-id> --no-config
```

`.env` and `.neon` are git-ignored and kept out of the Docker build.

## Deploy

### Render (recommended)

The free plan needs no credit card and includes 750 instance hours a month.

1. On [render.com](https://render.com), create a **Web Service** from the GitHub repo. Render detects the Dockerfile, so keep runtime = Docker. Pick the Frankfurt region; it's next to the Neon database.
2. Add `DATABASE_URL` as an environment variable: Neon's connection string, without quotes. Set the Health Check Path to `/api/health`. Render injects `PORT` itself.
3. Deploy. The first build takes a few minutes.

### Koyeb

Koyeb works the same way, but its free plan may ask for a credit card.

1. Create a Web Service from the repo and choose the **Dockerfile** builder.
2. Set the exposed port to `8080` and the health check to HTTP `/api/health`.
3. Add `DATABASE_URL` as a secret. Deploy.

### Keep-alive (cron-job.org)

Free instances go to sleep when nobody visits: Render after 15 minutes, Koyeb after an hour. Waking up takes about a minute, and a sleeping instance also stops the delay collector. So a ping keeps it awake around the clock, which also covers the way home in the evening and on weekends.

That's still free: Render's free plan has 750 instance hours per month and a month has at most 744, as long as this is the only free service in the Render workspace. The database isn't affected, because `/api/health` doesn't touch it. Neon still scales to zero at night and on weekends.

1. Create a free account on [cron-job.org](https://cron-job.org).
2. Add a cron job with URL `https://<your-app>/api/health`.
3. Schedule: **every 10 minutes**, all day, every day (crontab `*/10 * * * *`).
4. Optionally, turn on failure notifications so you hear about outages. cron-job.org switches a job off after too many failures in a row, so check now and then that it's still enabled.

### When Render doesn't start the app again

Sometimes Render stops the free instance and the pings don't wake it up. Render then answers them itself, with the header `x-render-routing: no-deploy`. Deploying the same version again brings the app back, so a GitHub workflow ([`keep-online.yml`](.github/workflows/keep-online.yml)) checks every 10 minutes and does that when the app has been stuck for 5 minutes. GitHub sometimes starts scheduled workflows late, and it switches them off after 60 days without a commit.

The workflow needs Render's deploy link (**Settings → Deploy Hook**) as the repository secret `RENDER_DEPLOY_HOOK`. The link works like a password, so don't put it anywhere else.

## iOS widget (Scriptable)

1. Install [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) (free).
2. Create a new script, paste in `ios-widget/schulweg-roulette.js` and name it *Schulweg-Roulette*.
3. The script talks to the live server at `https://schulweg-roulette.onrender.com`. To use your own deployment, enter its URL in the widget's *Parameter* field.
4. Add a medium Scriptable widget to the home screen. Long-press it, choose *Edit Widget*, set *Script* to *Schulweg-Roulette* and *When Interacting* to *Open URL*.
   Tapping the widget then opens the web dashboard.

The widget shows:

- **Top:** the recommended route with both totals, and when to leave.
- **Middle:** the next 3 departures with delays (amber +1–2 min, red ≥ +3 min).
- **Bottom:** the worst line this week.

The last good response is cached. If the server is asleep or the phone is offline, the widget shows that cache with an `offline · HH:MM` stamp and drops departures that have already left.
Small widgets show 2 departures.

## Android widget

`android-widget/src/main` is a complete source set:

- the provider
- the layout
- `widget_info.xml`
- strings and drawable
- the manifest

It uses only framework APIs (`HttpURLConnection`, `ExecutorService`, `org.json`), so it needs no dependencies.

1. In Android Studio, create a new project with the **No Activity** template.
   Choose Java, package `at.spengergasse.widget` and Minimum SDK 26.
2. Copy `android-widget/src/main/*` over `app/src/main/`, replacing `AndroidManifest.xml`.
3. `api_url` in `res/values/strings.xml` points at the live server. Change it if you deploy your own.
4. Run the app on your phone, then add the *Schulweg-Roulette* widget from the home-screen widget picker.

To add the widget to an existing app instead:

- copy the provider class and the `res/` files
- merge the `INTERNET` permission and the `<receiver>` block into your manifest
- adjust the package name

Behaviour:

- Tap the widget to refresh it.
- Android refreshes it on its own every 30 min, the platform minimum.
- Offline, it falls back to the last cached response, the same way the iOS widget does.
- For a local `http://` backend during development, add `android:usesCleartextTraffic="true"` to `<application>`.

## Data

Realtime data: [Wiener Linien OGD](https://www.data.gv.at/katalog/dataset/wiener-linien-echtzeitdaten-via-datendrehscheibe-wien) (CC BY 4.0).
S-Bahn and regional trains: ÖBB.
The average delay counts delayed trips only. A trip is logged once per stop, and only its highest observed delay is kept.
Delays are logged for every tracked line, school-area lines, trains and the lines on the way home included.

# Speech to Text

Web app that transcribes speech in real time (Hindi, English or a mix of both), stores every
transcription in a relational database and shows the history in a dashboard with full CRUD.

**Stack:** Java 17, Spring Boot 3, WebSocket, Spring Data JPA, PostgreSQL, plain HTML/JS frontend.
**Speech to text:** [faster-whisper](https://github.com/SYSTRAN/faster-whisper) running as a self hosted
container (open source). A Gemini based engine is also included as a switchable option.

## How it works

1. The browser records the microphone in short clips (about 4 seconds each).
2. Each clip goes to the backend over a WebSocket (`/ws/transcribe`).
3. The backend sends the clip to the configured speech engine and pushes the text back.
4. The text appears on the page while the user is still talking.
5. When the user clicks *Save*, the transcript is stored through the REST API and appears in the history table.

## Run it

### Option 1: Docker Compose (PostgreSQL + Whisper + app)

```bash
docker compose up --build
```

Open http://localhost:8080. The first start is slow because the Whisper model is downloaded once.

### Option 2: Run locally with the H2 profile (no database or Whisper container needed with Gemini)

```bash
export SPEECH_ENGINE=gemini
export GEMINI_API_KEY=your_key_here
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### Option 3: Local app + your own PostgreSQL

```bash
createdb speechdb
export DB_URL=jdbc:postgresql://localhost:5432/speechdb DB_USER=postgres DB_PASSWORD=postgres
mvn spring-boot:run
```

> Browsers only allow microphone access on `https://` or `http://localhost`. A deployed link must use HTTPS.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local PostgreSQL | Database connection |
| `SPEECH_ENGINE` | `whisper` | `whisper` or `gemini` |
| `WHISPER_URL` | `http://localhost:8000` | faster-whisper server |
| `WHISPER_MODEL` | `Systran/faster-whisper-small` | Use `...-medium` for better Hindi accuracy |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | empty, `gemini-2.5-flash` | Used when engine is `gemini` |
| `PORT` | `8080` | HTTP port |

## REST API

| Method | Path | Description |
|---|---|---|
| GET | `/api/transcriptions?q=&page=&size=` | Paged list, newest first, optional search |
| GET | `/api/transcriptions/{id}` | Single record |
| POST | `/api/transcriptions` | Create |
| PUT | `/api/transcriptions/{id}` | Update |
| DELETE | `/api/transcriptions/{id}` | Delete |

Body for POST / PUT:

```json
{ "title": "Standup notes", "content": "आज मैंने API integration पूरा किया", "language": "auto", "durationSeconds": 12 }
```

## Deploying

- **Database:** a free PostgreSQL on Neon, Supabase or Render. Put its JDBC URL in `DB_URL`.
- **App:** Render / Railway / Fly.io using the included `Dockerfile` (set the env vars above).
- **Speech engine:** Whisper needs a machine with a few GB of RAM. On a small free tier, deploy the app with
  `SPEECH_ENGINE=gemini`, or run the Whisper container on a VM (for example an Oracle Cloud free VM) and point
  `WHISPER_URL` at it.

## Known limitations

- Clips are transcribed one by one, so a word cut at a clip boundary can be recognised imperfectly.
- Whisper can print stray text on pure silence; stopping the recording during long pauses avoids this.
- Mixed Hindi and English accuracy improves a lot with the `medium` model.

## Project layout

```
src/main/java/com/krishna/speechtotext
├── config        WebSocket setup
├── controller    REST endpoints
├── dto           request objects with validation
├── exception     error handling
├── model         JPA entity
├── repository    Spring Data repository
├── service       business logic
└── speech        speech engines + WebSocket handler
src/main/resources/static   dashboard (index.html, app.js, style.css)
```

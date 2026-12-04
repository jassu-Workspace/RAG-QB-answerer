# Development

## Setup

### Prerequisites
- **Java 21 LTS** (JDK 21)
- **Python 3.10+** (optional, only for running automated pytest suite)

No Maven, Gradle, or Node.js is required. The project is designed with **Ponytail Ultra** principles to build directly using `javac` and run with `java`.

## 1-Click Autonomous Setup & Launch (Windows)

```powershell
# 1. Verify dependencies and compile backend (zero prompts)
.\i.ps1

# 2. Launch backend, serve Stitch web console, and open automatically in browser
.\s.ps1

# 3. Run complete automated test suite
.\t.ps1
```

## Compiling & Running Backend

### Windows
```cmd
cd backend
build.bat
run.bat
```

Or directly via PowerShell:
```powershell
cd backend
if (!(Test-Path bin)) { New-Item -ItemType Directory bin }
$files = Get-ChildItem -Recurse src -Filter *.java | ForEach-Object { $_.FullName }
javac -d bin $files
java -cp bin com.rag.Main
```

### Linux / macOS
```bash
cd backend
chmod +x build.sh run.sh
./build.sh
./run.sh
```

The backend starts in ~40 milliseconds on `http://localhost:8000`.

## Frontend Web Console

The single-page web console (built with Stitch MCP design system) is served directly by the Java 21 backend at:
`http://localhost:8000`

Static files are located in `frontend/`:
- `frontend/index.html` — Dual-pane layout (Document Ingestion Hub + Grounded Q&A Assistant)
- `frontend/styles.css` — Stitch *Synthetic Intelligence Matrix* dark glassmorphic styling
- `frontend/app.js` — Vanilla ES6+ reactive controller (no build step, zero dependencies)

## Running Automated Tests

```powershell
# Windows (1-click test runner)
.\t.ps1

# Or with pytest directly against a running backend
python -m pytest tests/test_api.py -v
```

## Quick Smoke Testing with curl

```bash
# Health Check
curl http://localhost:8000/health

# Upload Document
curl -X POST http://localhost:8000/upload -F "file=@test.txt"

# Query
curl -X POST http://localhost:8000/query \
  -H "Content-Type: application/json" \
  -d '{"question": "What is Python?", "top_k": 3}'

# List Documents
curl http://localhost:8000/documents

# Delete Document
curl -X DELETE http://localhost:8000/documents/{doc_id}
```

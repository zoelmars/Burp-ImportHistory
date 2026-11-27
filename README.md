# Burp History Importer

A Burp Suite extension that brings persistent HTTP history to **Burp Suite Community Edition**.

Burp Community only supports *temporary projects* — close Burp and your history is gone. This extension lets you export your history at the end of a session (using Burp's native **Save items → XML**), and re-import it in the next session into a familiar HTTP-history-like table.

## Why

- Community Edition cannot save/open project files (`.burp`)
- Exporting items gives you static XML files that Burp itself cannot "reopen" as a session
- This extension closes that gap: **export today → import tomorrow**, with everything merged into one list

## Features

- **Import one or many XML files** — day 1 + day 2 + day 3 all merge into a single table
- **HTTP history-style table**: `# | Time | Method | Host | Path | Status | Len | MIME | Source`
- **Sorted by time** (each file is tagged with its XML `exportTime`; original order is preserved inside each file)
- **Full request/response viewer** using Burp's native HTTP editors (syntax highlighting included)
- **Editor layout switcher**: Tabs / Horizontal / Vertical (like HTTP history in Burp)
- **Right-click actions**: Send to Repeater, Send to Intruder, Copy URL, Copy raw request
- **Optional deduplication** — skip exact duplicate requests (SHA-256) across all imported files

## Requirements

- Burp Suite Community or Pro with the Montoya API (Burp 2023.1+)
- JDK 17+ (build only)

## Build

```bash
./build.sh
```

Produces `history-importer.jar`. The Montoya API jar is already bundled in `libs/`, no other dependencies needed.

## Install

1. Burp → **Extensions** → **Add**
2. Extension type: **Java**
3. Select `history-importer.jar`
4. A new **History Importer** tab appears

## Usage

**End of session (export):**

1. In **HTTP history**, select all entries
2. Right-click → **Save items** → save as XML (e.g. `day1.xml`)

**Next session (import):**

1. Load the extension (or keep it loaded)
2. **History Importer** tab → **Import XML...** → select one or more XML files
3. Browse the merged table, click an entry to view its request/response
4. Right-click an entry → **Send to Repeater / Intruder**

## Limitations

- Burp's XML export has **no per-request timestamp**, so cross-file ordering uses each file's `exportTime` (within a file, the original order is kept)
- Imported data lives only for the current session — re-import your XML files each time (by design, since this mirrors the export workflow)
- Items cannot be injected back into the native Proxy history or Site map — the Burp API does not allow it, so this extension keeps its own parallel view instead

## Disclaimer

Only use against systems you are authorized to test. Keep your exported XML files safe — they contain raw requests, potentially including session tokens.

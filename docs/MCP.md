# API locale e MCP

Scrivimi espone un'API HTTP solo su `127.0.0.1:8769`. Non ascolta sulla rete Wi‑Fi e ogni richiesta richiede il token casuale mostrato in **+ → API / MCP**.

## Collegamento da PC

```bash
adb forward tcp:8769 tcp:8769
export SCRIVIMI_TOKEN="token-mostrato-dall-app"
python tools/scrivimi_mcp.py
```

Configurazione MCP:

```json
{
  "mcpServers": {
    "scrivimi": {
      "command": "python",
      "args": ["D:/Temporanea/MyChat/tools/scrivimi_mcp.py"],
      "env": { "SCRIVIMI_TOKEN": "token-mostrato-dall-app" }
    }
  }
}
```

## Tool disponibili

- `status`
- `list_chats`
- `select_chat`
- `read_messages`
- `send_message`
- `schedule_message`
- `create_auto_reply`
- `sync_contacts`

L'IA non riceve chiavi private, database o file media. Può leggere la chat aperta e compiere le stesse azioni dell'interfaccia. Il token si revoca cancellando i dati dell'app.

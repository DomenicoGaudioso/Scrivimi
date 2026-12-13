#!/usr/bin/env python3
"""Bridge MCP stdio verso l'API locale di Scrivimi.

Richiede `adb forward tcp:8769 tcp:8769` e il token mostrato in
Scrivimi > + > API / MCP, passato in SCRIVIMI_TOKEN.
"""
import json
import os
import sys
import urllib.error
import urllib.request

BASE = os.environ.get("SCRIVIMI_API", "http://127.0.0.1:8769")
TOKEN = os.environ.get("SCRIVIMI_TOKEN", "")


def call(method, path, payload=None):
    data = None if payload is None else json.dumps(payload).encode()
    request = urllib.request.Request(
        BASE + path,
        data=data,
        method=method,
        headers={"Content-Type": "application/json", "X-Scrivimi-Token": TOKEN},
    )
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            return json.loads(response.read().decode())
    except urllib.error.HTTPError as error:
        return {"error": error.code, "body": error.read().decode(errors="replace")}
    except Exception as error:
        return {"error": str(error)}


TOOLS = {
    "status": {"description": "Stato di Scrivimi, contatto aperto e numero chat.", "inputSchema": {"type": "object", "properties": {}}},
    "list_chats": {"description": "Elenca le chat private disponibili.", "inputSchema": {"type": "object", "properties": {}}},
    "select_chat": {
        "description": "Apre la chat di un contatto.",
        "inputSchema": {"type": "object", "properties": {"contact": {"type": "string"}}, "required": ["contact"]},
    },
    "read_messages": {"description": "Legge i messaggi della chat aperta.", "inputSchema": {"type": "object", "properties": {}}},
    "send_message": {
        "description": "Invia un testo nella chat aperta.",
        "inputSchema": {"type": "object", "properties": {"text": {"type": "string"}}, "required": ["text"]},
    },
    "schedule_message": {
        "description": "Programma un testo nella chat aperta.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string"}, "delay_minutes": {"type": "integer", "minimum": 1}},
            "required": ["text", "delay_minutes"],
        },
    },
    "create_auto_reply": {
        "description": "Crea una risposta automatica per la chat aperta.",
        "inputSchema": {
            "type": "object",
            "properties": {"keyword": {"type": "string"}, "reply": {"type": "string"}},
            "required": ["keyword", "reply"],
        },
    },
    "sync_contacts": {"description": "Sincronizza la rubrica locale.", "inputSchema": {"type": "object", "properties": {}}},
}


def invoke(name, arguments):
    routes = {
        "status": ("GET", "/v1/status", None),
        "list_chats": ("GET", "/v1/contacts", None),
        "read_messages": ("GET", "/v1/messages", None),
        "sync_contacts": ("POST", "/v1/sync-contacts", {}),
    }
    if name in routes:
        method, path, payload = routes[name]
        return call(method, path, payload)
    if name == "select_chat":
        return call("POST", "/v1/select", {"contact": arguments.get("contact", "")})
    if name == "send_message":
        return call("POST", "/v1/send", {"text": arguments.get("text", "")})
    if name == "schedule_message":
        return call("POST", "/v1/schedule", {
            "text": arguments.get("text", ""),
            "delayMinutes": arguments.get("delay_minutes", 1),
        })
    if name == "create_auto_reply":
        return call("POST", "/v1/bot", {
            "keyword": arguments.get("keyword", ""),
            "reply": arguments.get("reply", ""),
        })
    raise ValueError("unknown tool: " + name)


def respond(identifier, result=None, error=None):
    message = {"jsonrpc": "2.0", "id": identifier}
    if error is not None:
        message["error"] = {"code": -32000, "message": str(error)}
    else:
        message["result"] = result
    sys.stdout.write(json.dumps(message) + "\n")
    sys.stdout.flush()


for line in sys.stdin:
    try:
        request = json.loads(line)
        if "id" not in request:
            continue
        method = request.get("method")
        params = request.get("params") or {}
        if method == "initialize":
            respond(request["id"], {
                "protocolVersion": params.get("protocolVersion", "2024-11-05"),
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "scrivimi", "version": "1.0.0"},
            })
        elif method == "tools/list":
            respond(request["id"], {"tools": [
                {"name": key, **value} for key, value in TOOLS.items()
            ]})
        elif method == "tools/call":
            name = params.get("name")
            result = invoke(name, params.get("arguments") or {})
            respond(request["id"], {"content": [{"type": "text", "text": json.dumps(result, ensure_ascii=False)}]})
        else:
            respond(request["id"], error="unsupported method")
    except Exception as error:
        respond(None, error=str(error))
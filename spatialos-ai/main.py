from __future__ import annotations

import sys
from pathlib import Path

import uvicorn

SPATIALOS_ROOT = Path(__file__).resolve().parent
if str(SPATIALOS_ROOT) not in sys.path:
    sys.path.insert(0, str(SPATIALOS_ROOT))

from bootstrap import bootstrap_application  # noqa: E402
from config.settings_loader import SettingsLoader  # noqa: E402

settings = SettingsLoader.load()
app = bootstrap_application(settings=settings)


if __name__ == "__main__":
    uvicorn.run(
        app,
        host=settings.server.host,
        port=settings.server.port,
        ws_ping_interval=30.0,
        ws_ping_timeout=60.0,
    )

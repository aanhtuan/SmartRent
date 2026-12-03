"""Build the current checkout before starting the configured local backend."""

import json
import os
from pathlib import Path
import socket
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    config = json.loads((root / ".local/real-ai-runtime.json").read_text())
    if any(config.get(key) != value for key, value in {
        "SMARTRENT_DATA_MODE": "real",
        "SMARTRENT_AI_REAL_DATA_APPROVED": "true",
        "SMARTRENT_GEMINI_ENABLED": "true",
    }.items()):
        raise SystemExit("Expected the existing approved real-data AI configuration.")

    port = int(config.get("SERVER_PORT", "8080"))
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=2):
            raise SystemExit(f"Port {port} is busy; stop the backend gracefully first.")
    except OSError:
        pass

    # Fail before starting if compilation/package fails. Never reuse the old
    # .local/runtime JAR, which can predate features in this checkout.
    build_env = os.environ.copy()
    build_env["JAVA_HOME"] = config["JAVA_HOME"]
    subprocess.run(
        ["./mvnw", "-o", "--batch-mode", "--no-transfer-progress", "-DskipTests", "package"],
        cwd=root / "backend", env=build_env, check=True,
    )
    jar = root / "backend/target/smartrent-backend-0.0.1-SNAPSHOT.jar"
    if not jar.is_file():
        raise SystemExit("The current backend JAR was not produced.")

    env = os.environ.copy()
    env.update(config)
    log_path = root / ".local/logs/real-ai-runtime.log"
    log_path.parent.mkdir(parents=True, exist_ok=True)
    with log_path.open("ab", buffering=0) as log:
        process = subprocess.Popen(
            [str(Path(config["JAVA_HOME"]) / "bin/java"), "-jar", str(jar)],
            cwd=root, env=env, stdout=log, stderr=subprocess.STDOUT,
            stdin=subprocess.DEVNULL, start_new_session=True,
        )
    (root / ".local/internal-backend.pid").write_text(f"{process.pid}\n")
    print("Current backend launched; verify health, login and runtime capabilities.")


if __name__ == "__main__":
    main()

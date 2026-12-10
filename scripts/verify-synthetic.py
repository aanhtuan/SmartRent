"""Run HTTP/browser acceptance and recovery exclusively on a disposable PostgreSQL runtime."""
import json
import os
from pathlib import Path
import subprocess
import time
import sys
import signal
from runtime_source import source_identity


def run_acceptance(arguments, label):
    root = Path(__file__).resolve().parents[1]
    local = root / '.local'
    local.mkdir(exist_ok=True)
    runtime, stop = local / 'operations-runtime.json', local / 'operations-runtime.stop'
    # Never connect to a runtime left by another process/run.
    if runtime.exists() or stop.exists():
        raise SystemExit('An operations harness file already exists. Check that harness before removing its stale files.')
    env = os.environ.copy()
    identity = source_identity(root)
    env.update(SMARTRENT_RUNTIME_HARNESS='1', SMARTRENT_RECOVERY_DRILL='1',
               SMARTRENT_RECOVERY_REQUIRE_REPAIR_EVIDENCE='1' if any(
                   'technicians-live.spec.ts' in argument or 'repair-payments-live.spec.ts' in argument
                   for argument in arguments) else '0',
               SMARTRENT_LIVE_EVAL='false', SMARTRENT_RUNTIME_REVISION=identity['revision'],
               SMARTRENT_RUNTIME_SOURCE_FINGERPRINT=identity['source_fingerprint'])
    # Credentials are generated inside the harness and remain in a mode-0600 ignored file.
    log_path = local / f'synthetic-{label}-runtime.log'
    with log_path.open('w') as log:
        process = subprocess.Popen(['./mvnw', '--batch-mode', '--no-transfer-progress', '-Dtest=InternalRuntimeHarness', 'test'],
                                   cwd=root / 'backend', env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        failed = True
        try:
            deadline = time.monotonic() + 180
            while not runtime.exists():
                if process.poll() is not None or time.monotonic() > deadline:
                    raise RuntimeError(f'Synthetic startup failed; inspect {log_path}')
                time.sleep(.5)
            config = json.loads(runtime.read_text())
            if config.get('data_mode') != 'synthetic':
                raise RuntimeError('Refusing a non-synthetic runtime.')
            if source_identity(root) != identity:
                raise RuntimeError('Source changed during startup; rebuild before verification.')
            result = subprocess.run(['npm', 'run', 'test:e2e:synthetic', '--', *arguments,
                                     '--output', f'test-results-synthetic/{label}'], cwd=root / 'frontend', env=env)
            failed = result.returncode != 0
        finally:
            if process.poll() is None:
                stop.touch(mode=0o600)
                try:
                    process.wait(timeout=60)
                except subprocess.TimeoutExpired:
                    os.killpg(process.pid, signal.SIGTERM)
                    process.wait(timeout=15)
            # Normal cleanup belongs to the harness. Preserve unexpected leftovers for diagnosis.
        if failed or process.returncode:
            raise SystemExit(f'Synthetic acceptance or recovery failed. See browser output and {log_path}')
        runtime_log = log_path.read_text()
        if any(marker in runtime_log for marker in (
            'HttpMessageNotWritableException', 'RecycleRequiredException',
            'Graceful shutdown aborted', 'bean still running after timeout',
        )):
            raise SystemExit(f'Synthetic SSE/shutdown regression. Inspect {log_path}')
    print(f'PASS {label}: isolated browser acceptance, PostgreSQL restore and media recovery; disposable runtime stopped.', flush=True)


def main():
    if sys.argv[1:]:
        run_acceptance(sys.argv[1:], 'selected')
        return
    # Each suite gets its own database/server, so accumulated successful logins
    # cannot exhaust the real per-IP limiter and couple unrelated journeys.
    # Keep production login limits unchanged and retain screenshots per suite.
    root = Path(__file__).resolve().parents[1]
    specs = sorted((root / 'frontend/tests/e2e').glob('*-live.spec.ts'))
    if not specs:
        raise SystemExit('No synthetic acceptance suites found.')
    for spec in specs:
        run_acceptance([spec.name], spec.stem)


if __name__ == '__main__':
    main()

"""Identify the source used for a build, including uncommitted changes."""
import hashlib
from pathlib import Path
import subprocess


def source_identity(root: Path):
    files = sorted((root / 'backend/src/main').rglob('*')) + [root / 'backend/pom.xml']
    digest = hashlib.sha256()
    for file in files:
        if file.is_file():
            digest.update(str(file.relative_to(root)).encode() + b'\0' + file.read_bytes() + b'\0')
    revision = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip()
    return {'revision': revision, 'source_fingerprint': digest.hexdigest()}

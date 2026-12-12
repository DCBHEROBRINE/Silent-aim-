#!/usr/bin/env python3
"""Fail the build if the JAR descriptor or its main class is missing."""
import re
import sys
import zipfile
from pathlib import Path

def verify(path: Path):
    with zipfile.ZipFile(path) as jar:
        text = jar.read('plugin.yml').decode('utf-8')
        name = re.search(r'^name:\s*[\'"]?([^\s\'"]+)', text, re.M)
        main = re.search(r'^main:\s*[\'"]?([^\s\'"]+)', text, re.M)
        if not name or name.group(1) != 'BrinelandWildWest':
            raise ValueError('JAR is not the BrinelandWildWest plugin')
        if not main:
            raise ValueError('plugin.yml is missing main')
        entry = main.group(1).replace('.', '/') + '.class'
        if jar.read(entry)[:4] != b'\xca\xfe\xba\xbe':
            raise ValueError(f'{entry} is not a valid class file')
        bad = jar.testzip()
        if bad:
            raise ValueError(f'Corrupt ZIP entry: {bad}')
        print(f'Verified plugin {name.group(1)} and main class {entry}')

if __name__ == '__main__':
    try:
        if len(sys.argv) != 2:
            raise ValueError('Usage: verify_artifact.py <plugin.jar>')
        verify(Path(sys.argv[1]))
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        print(f'ERROR: Invalid plugin JAR: {exc}', file=sys.stderr)
        sys.exit(1)

"""Brings all data files up to date and skips those with nothing new."""
import subprocess
import sys
from pathlib import Path

for tool in 'flags', 'shapes', 'places', 'waters', 'subdivisions':
    if subprocess.run([sys.executable, Path(__file__).with_name(f'{tool}.py')]).returncode:
        sys.exit(1)

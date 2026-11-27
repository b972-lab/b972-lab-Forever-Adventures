#!/usr/bin/env python3
"""Generate and compile a chapter after an agent has translated its prompt into authoring source."""
import argparse
import subprocess
import sys
from assemble_chapters import ROOT, read


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('chapter')
    options = parser.parse_args()
    entries = {chapter['id']: chapter for chapter in read(ROOT / 'chapters' / 'catalog.json')}
    if options.chapter not in entries:
        parser.error('chapter must exist in the catalog')
    for tool in ('author_chapter.py', 'chapter_media.py', 'validate_chapters.py'):
        arguments = [options.chapter] if tool != 'validate_chapters.py' else []
        subprocess.run([sys.executable, f'tools/{tool}', *arguments], cwd=ROOT, check=True)
    command = [sys.executable, 'tools/package_release.py']
    if entries[options.chapter].get('kind') == 'verification':
        command.append('--proof')
    subprocess.run(command, cwd=ROOT, check=True)


if __name__ == '__main__':
    main()

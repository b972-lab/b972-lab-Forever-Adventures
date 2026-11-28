#!/usr/bin/env python3
"""Build a candidate JAR, verify its contents and write its SHA-256 checksum."""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile
from assemble_chapters import ROOT

VERSION = next(line.split('=', 1)[1].strip() for line in (ROOT / 'gradle.properties').read_text().splitlines()
               if line.startswith('mod_version='))
JAR_NAME = f'forever-adventures-{VERSION}.jar'


def package_proof_install(jar, checksum, digest, output):
    bundle = output / f'forever-adventures-{VERSION}-proof-install.zip'
    entry = f'mods/{jar.name}'
    with ZipFile(bundle, 'w', ZIP_DEFLATED) as archive:
        archive.write(jar, entry, compress_type=ZIP_STORED)
        archive.write(ROOT / 'INSTALL_TIDEGLASS.md', 'INSTALL.md')
        archive.write(checksum, f'mods/{checksum.name}')
    with ZipFile(bundle) as archive:
        if archive.testzip() is not None or hashlib.sha256(archive.read(entry)).hexdigest() != digest:
            raise ValueError('The install ZIP does not contain the verified proof JAR')
    return bundle


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--proof', action='store_true', help='Include the optional Tideglass verification adventure')
    args = parser.parse_args()
    subprocess.run([sys.executable, 'tools/validate_chapters.py'], cwd=ROOT, check=True)
    wrapper = 'gradlew.bat' if sys.platform == 'win32' else './gradlew'
    command = [wrapper, 'build']
    if os.environ.get('FA_GRADLE_OFFLINE') == '1':
        command.append('--offline')
    if args.proof:
        command.append('-PincludeProof')
    subprocess.run(command, cwd=ROOT, check=True)
    jar = ROOT / 'build' / 'libs' / JAR_NAME
    with ZipFile(jar) as packaged:
        bad = packaged.testzip()
        if bad is not None:
            raise ValueError(f'Jar entry checksum failed: {bad}')
        required = {'META-INF/neoforge.mods.toml',
                    'dev/foreveradventures/ForeverAdventures.class',
                    'data/forever_adventures/dimension/adventures.json',
                    'assets/forever_adventures/sounds.json'}
        proof_entry = 'data/forever_adventures/adventures/tideglass_lockhouse/manifest.json'
        if (proof_entry in packaged.namelist()) != args.proof:
            raise ValueError('Packaged verification chapter does not match the requested artifact')
        missing = required.difference(packaged.namelist())
        if missing:
            raise ValueError(f'Jar is missing required resources: {sorted(missing)}')
        print(f'Verified {len(packaged.namelist())} ZIP entries.')
    output = ROOT / 'dist'
    output.mkdir(exist_ok=True)
    artifact = JAR_NAME.replace('.jar', '-proof.jar') if args.proof else JAR_NAME
    packaged_jar = output / artifact
    shutil.copyfile(jar, packaged_jar)
    digest = hashlib.sha256(packaged_jar.read_bytes()).hexdigest()
    checksum = output / (artifact + '.sha256')
    checksum.write_text(f'{digest}  {artifact}\n', encoding='utf-8')
    print(f'Candidate {packaged_jar}')
    print(f'SHA-256 {digest}')
    if args.proof:
        print(f'Install ZIP {package_proof_install(packaged_jar, checksum, digest, output)}')


if __name__ == '__main__':
    main()

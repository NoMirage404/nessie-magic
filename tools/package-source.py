"""Create a reviewable source archive without caches, APKs, signing keys or unrelated files."""
from pathlib import Path
import zipfile
import re

root = Path(__file__).resolve().parent.parent
out = root / 'dist'
out.mkdir(exist_ok=True)
root_files = [
    'README.md', 'AGENTS.md', 'CHANGELOG.md', 'PRIVACY.md', 'CONTRIBUTING.md',
    'THIRD_PARTY_NOTICES.md', 'LICENSE', '.gitignore',
    'settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', 'gradlew', 'gradlew.bat',
]
directories = ['app', 'core', 'extension-api', 'test-editor', 'docs', 'licenses', 'tools', '.github', 'gradle']
excluded = {'build', '.gradle', '.kotlin', '.tools', '.git', '.idea', '__pycache__', 'dist'}
allowed = {'.kt', '.kts', '.xml', '.aidl', '.json', '.md', '.yml', '.yaml', '.properties', '.bat', '.ps1', '.py', '.txt', '.pro'}
artwork = {'app/src/main/res/drawable-xxxhdpi/ic_nessie.png'}
paths = [root / name for name in root_files]
for directory in directories:
    for path in (root / directory).rglob('*'):
        relative = path.relative_to(root)
        if path.is_file() and not excluded.intersection(relative.parts):
            if path.suffix in allowed or relative.as_posix() in artwork | {'gradle/wrapper/gradle-wrapper.jar'}:
                paths.append(path)
version = re.search(r'versionName = "([^"]+)"', (root / 'app/build.gradle.kts').read_text(encoding='utf-8')).group(1)
archive = out / f'Nessie-Magic-{version}-source.zip'
with zipfile.ZipFile(archive, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for path in sorted(set(paths)):
        relative = path.relative_to(root).as_posix()
        info = zipfile.ZipInfo('Nessie-Magic/' + relative)
        info.create_system = 3
        info.external_attr = (0o100755 if relative == 'gradlew' else 0o100644) << 16
        info.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(info, path.read_bytes())
print(f'{archive.name}: {len(paths)} files, {archive.stat().st_size} bytes')

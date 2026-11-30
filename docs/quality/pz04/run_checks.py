"""Повторяемая локальная проверка ПР4 МДК.03.02; без экспериментов МДК.01.04."""
from pathlib import Path
from datetime import datetime, timezone
import hashlib
import json
import os
import platform
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / 'docs/quality/pz04/diagnostics'


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    java = os.environ.get('PZ04_JAVA') or '/opt/homebrew/opt/openjdk@21/bin/java'
    if not Path(java).is_file():
        java = shutil.which('java')
    if not java:
        raise SystemExit('Не найдена Java; задайте PZ04_JAVA путём к Java 17 или новее.')
    command = [java, '-jar', 'gradle/wrapper/gradle-wrapper.jar', ':app:testDebugUnitTest',
               '--tests', 'com.kitchino.app.dishbatch.diagnostics.*',
               '--tests', 'com.kitchino.app.dishbatch.domain.*',
               '--tests', 'com.kitchino.app.dishbatch.data.*', '--rerun-tasks', '--console=plain']
    files = sorted((ROOT / 'app/src/test/java/com/kitchino/app/dishbatch').rglob('*.kt'))
    files += sorted((ROOT / 'app/src/main/java/com/kitchino/app/dishbatch').rglob('*.kt'))
    manifest = {str(p.relative_to(ROOT)): hashlib.sha256(p.read_bytes()).hexdigest() for p in files}
    metadata = {'started_utc': datetime.now(timezone.utc).isoformat(),
                'os': platform.platform(), 'command': command, 'source_sha256': manifest}
    for name, args in {'java_version': [java, '-version'], 'lsof_version': ['lsof', '-v']}.items():
        result = subprocess.run(args, cwd=ROOT, capture_output=True, text=True)
        metadata[name] = result.stdout + result.stderr
        metadata[name + '_exit_code'] = result.returncode
    with (OUT / 'local-check.log').open('w') as log:
        log.write('COMMAND: ' + ' '.join(command) + '\n')
        log.flush()
        result = subprocess.run(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    metadata['exit_code'] = result.returncode
    metadata['finished_utc'] = datetime.now(timezone.utc).isoformat()
    totals = dict.fromkeys(('tests', 'failures', 'errors', 'skipped'), 0)
    for path in (ROOT / 'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
        suite = ET.parse(path).getroot()
        if suite.get('name', '').startswith('com.kitchino.app.dishbatch.'):
            for key in totals:
                totals[key] += int(suite.get(key, 0))
    metadata['junit_top_level'] = totals
    (OUT / 'local-check.json').write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + '\n')
    print('Gradle exit:', result.returncode)
    print('JUnit top-level:', totals)
    print('Журнал:', OUT / 'local-check.log')
    if result.returncode == 0 and (totals['tests'] == 0 or totals['failures'] or totals['errors']):
        raise SystemExit('Набор не выполнен успешно: проверьте JUnit.')
    return result.returncode


if __name__ == '__main__':
    sys.exit(main())

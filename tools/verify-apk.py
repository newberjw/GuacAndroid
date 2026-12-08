"""Inspect the production APK. Requires the documented SDK/JDK; never signs/uploads."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('apk', type=Path)
args = parser.parse_args()
# Compare against this checkout's declared candidate, not a stale release number.
build_config = (Path(__file__).resolve().parents[1] / 'app/build.gradle.kts').read_text(encoding='utf-8')
versions = re.findall(r'^\s*versionName\s*=\s*"([^"]+)"\s*$', build_config, re.M)
codes = re.findall(r'^\s*versionCode\s*=\s*(\d+)\s*$', build_config, re.M)
if len(versions) != 1 or len(codes) != 1:
    sys.exit('Expected one literal versionName and versionCode in app/build.gradle.kts')
sdk = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or '')
suffix = '.bat' if os.name == 'nt' else ''
analyzer = sdk / 'cmdline-tools/latest/bin' / ('apkanalyzer' + suffix)
aapt = sdk / 'build-tools/37.0.0' / ('aapt2.exe' if os.name == 'nt' else 'aapt2')
signer = sdk / 'build-tools/37.0.0' / ('apksigner' + suffix)
for tool in (analyzer, aapt, signer):
    if not tool.is_file():
        sys.exit('Required SDK tool missing: ' + str(tool))

def run(tool, *options, check=True):
    command = [str(tool)]
    if os.name == 'nt' and tool in (analyzer, signer):
        # Invoke the same official Java entry points without batch expansion of SDK
        # paths containing spaces. Keep Java and every argument separate.
        java = Path(os.environ.get('JAVA_HOME', '')) / 'bin/java.exe'
        if not java.is_file():
            sys.exit('Set JAVA_HOME to the documented JDK')
        command = ([str(java), '-Dcom.android.sdklib.toolsdir=' + str(analyzer.parent.parent),
                    '-classpath', str(analyzer.parent.parent / 'lib/apkanalyzer-classpath.jar'),
                    'com.android.tools.apk.analyzer.ApkAnalyzerCli'] if tool == analyzer else
                   [str(java), '-jar', str(signer.parent / 'lib/apksigner.jar')])
    result = subprocess.run(command + list(map(str, options)), capture_output=True, text=True,
                            encoding='utf-8', errors='replace', timeout=90)
    if check and result.returncode:
        sys.exit(result.stderr or result.stdout)
    return result

failures = []
def require(condition, message):
    if not condition:
        failures.append(message)

ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.fromstring(run(analyzer, 'manifest', 'print', args.apk).stdout)
app = manifest.find('application')
uses = manifest.find('uses-sdk')
require(manifest.get('package') == 'dev.guacandroid', 'Unexpected production package')
require(manifest.get(ns+'versionName') == versions[0], 'APK version name differs from source')
require(manifest.get(ns+'versionCode') == codes[0], 'APK version code differs from source')
require(uses.get(ns+'minSdkVersion') == '26', 'Unexpected minimum SDK')
require(uses.get(ns+'targetSdkVersion') == '37', 'Unexpected target SDK')
require(app.get(ns+'debuggable', 'false') == 'false', 'APK is debuggable')
require(app.get(ns+'testOnly', 'false') == 'false', 'APK is test-only')
require(app.get(ns+'allowBackup') == 'false', 'Backup not disabled')
require(app.get(ns+'usesCleartextTraffic') == 'false', 'Cleartext not disabled')
require(app.get(ns+'label') == 'GuacAndroid', 'Unexpected application label')
permissions = sorted(e.get(ns+'name') for e in manifest.findall('uses-permission'))
require(set(permissions) == {'android.permission.INTERNET', 'android.permission.ACCESS_LOCAL_NETWORK',
        'android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_SPECIAL_USE',
        'android.permission.POST_NOTIFICATIONS',
        'dev.guacandroid.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'}, 'Unexpected permissions')
service=next((e for e in app.findall('service') if e.get(ns+'name')=='dev.guacandroid.RemoteSessionService'),None)
require(service is not None and service.get(ns+'exported')=='false' and service.get(ns+'foregroundServiceType') in ('specialUse','0x40000000'), 'Session service misconfigured')
exported = []
for e in app:
    if e.get(ns+'exported') == 'true':
        name = e.get(ns+'name')
        exported.append({'type':e.tag, 'name':name, 'permission':e.get(ns+'permission')})
        require(name == 'dev.guacandroid.MainActivity' or (
            name == 'androidx.profileinstaller.ProfileInstallReceiver' and
            e.get(ns+'permission') == 'android.permission.DUMP'), 'Unexpected exported component')

resources = run(aapt, 'dump', 'resources', args.apk).stdout
def xml_resource(name):
    match = re.search(r'resource\s+\S+\s+xml/' + re.escape(name) + r'\s*\n\s*\(\) \(file\) (\S+)', resources)
    require(match is not None, 'Missing XML resource: ' + name)
    return run(aapt, 'dump', 'xmltree', args.apk, '--file', match[1]).stdout if match else ''

network = xml_resource('network_security_config')
require('cleartextTrafficPermitted=false' in network, 'Missing release cleartext restriction')
require('domain-config' not in network and 'debug-overrides' not in network, 'Nonproduction network exceptions')
require('src="system"' in network and 'src=@' not in network, 'Unexpected certificate trust anchors')
legacy_backup = xml_resource('backup_rules')
backup = xml_resource('data_extraction_rules')
require('cloud-backup' in backup and 'device-transfer' in backup, 'Missing backup/transfer rules')
for domain in ('root', 'file', 'database', 'sharedpref', 'external'):
    require('domain="'+domain+'"' in legacy_backup, 'Missing legacy backup exclusion: '+domain)
    require(backup.count('domain="'+domain+'"') == 2, 'Missing cloud/transfer exclusion: '+domain)

with zipfile.ZipFile(args.apk) as archive:
    names = archive.namelist()
    require(not any(re.search(r'\.(?:pem|p12|jks|keystore|hprof|mp4)$', n, re.I) for n in names), 'Private/test material packaged')
    require(not any('fixture' in n.lower() or 'screenshot' in n.lower() for n in names), 'Test content packaged')
    for name in ('THIRD-PARTY-NOTICES.txt', 'RUNTIME-NOTICES.txt'):
        require('assets/session/'+name in names, 'Missing bundled notice: '+name)
    guac_name = next((n for n in names if n.endswith('/guacamole-1.6.0.js')), None)
    if guac_name is None:
        guac_name = next((n for n in names if n.endswith('/guacamole-common-js-1.6.0.js')), None)
    if guac_name is None:
        guac_name = next((n for n in names if n.endswith('/guacamole.js')), None)
    require(guac_name is not None, 'Official Guacamole bundle missing')
    if guac_name:
        require(hashlib.sha256(archive.read(guac_name)).hexdigest() ==
                'b31a4384599f7498bcabf91ed934124ea5df30231310aa78407d3c3754287633', 'Guacamole bundle changed')
    suspicious = re.compile(rb'(?i)(?:[A-Z]:[\\/]Users[\\/]|[A-Z]:[\\/]ProgramData[\\/]|-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----|fixture-password|NOT-FOR-DISTRIBUTION\.p12)')
    for name in names:
        data = archive.read(name)
        require(not suspicious.search(data) and not suspicious.search(data.replace(b'\x00', b'')),
                'Sensitive/local test pattern in '+name)
    abis = sorted({n.split('/')[1] for n in names if n.startswith('lib/')})
    require(not abis or {'arm64-v8a', 'armeabi-v7a', 'x86', 'x86_64'}.issubset(abis), 'Architecture support narrowed')

signature = run(signer, 'verify', '--verbose', '--print-certs', args.apk, check=False)
signed = signature.returncode == 0
if not signed:
    require('Missing META-INF/MANIFEST.MF' in signature.stderr or 'No signatures' in signature.stderr or
            'DOES NOT VERIFY' in signature.stderr, 'Unexpected signing tool failure')
report = {'apk':args.apk.name, 'sha256':hashlib.sha256(args.apk.read_bytes()).hexdigest(),
          'package':manifest.get('package'), 'versionName':manifest.get(ns+'versionName'),
          'versionCode':manifest.get(ns+'versionCode'), 'minSdk':uses.get(ns+'minSdkVersion'),
          'targetSdk':uses.get(ns+'targetSdkVersion'), 'debuggable':False, 'cleartext':False,
          'permissions':permissions, 'exportedComponents':exported, 'nativeArchitectures':abis,
          'signingStatus':'signature verifies; owner must approve identity' if signed else 'unsigned; not installable or distributable',
          'failures':failures,
          'scope':'Structural/pattern checks, not proof of absolute security or absence of personal data. Review certificate and source separately.'}
print(json.dumps(report, indent=2))
sys.exit(1 if failures else 0)

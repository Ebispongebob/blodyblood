"""从正式 APK 生成清单，只写标准输出。"""
import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('apk', type=Path)
parser.add_argument('--previous', type=Path, help='当前线上清单的本地副本，缺省关闭镜像')
args = parser.parse_args()

enabled = False
if args.previous:
    previous = json.loads(args.previous.read_text(encoding='utf-8'))
    enabled = previous.get('ossDownloadEnabled', False)
    if type(enabled) is not bool:
        parser.error('ossDownloadEnabled 必须是布尔值')

apk = args.apk
subprocess.run(['apksigner', 'verify', str(apk)], check=True, stdout=subprocess.DEVNULL)
badging = subprocess.check_output(['aapt', 'dump', 'badging', str(apk)], text=True)
package = re.match(r"package: name='com\.blodyblood\.app' versionCode='([1-9][0-9]*)' versionName='([0-9]+\.[0-9]+\.[0-9]+)'", badging)
if not package:
    parser.error('包名或版本格式错误')
code, name = package.groups()
if int(code) > 2147483647 or any(str(int(n)) != n or int(n) > 2147483647 for n in name.split('.')):
    parser.error('版本超出范围或有前导零')
if apk.name != f'blodyblood-{name}.apk':
    parser.error(f'文件名应为 blodyblood-{name}.apk')

sha256 = hashlib.sha256()
with apk.open('rb') as stream:
    for chunk in iter(lambda: stream.read(1024 * 1024), b''):
        sha256.update(chunk)
print(json.dumps({
    'versionName': name,
    'versionCode': int(code),
    'size': apk.stat().st_size,
    'sha256': sha256.hexdigest(),
    'apkUrl': f'https://apk.gaminghot.site/releases/v{name}/{apk.name}',
    'githubUrl': f'https://github.com/Ebispongebob/blodyblood/releases/download/v{name}/{apk.name}',
    'ossDownloadEnabled': enabled,
}, indent=2))

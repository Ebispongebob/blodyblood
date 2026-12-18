"""从正式 APK 生成清单，只写标准输出。"""
import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path


def unique_object(pairs):
    fields = dict(pairs)
    if len(fields) != len(pairs):
        raise ValueError('清单包含重复键')
    return fields


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('apk', type=Path)
source = parser.add_mutually_exclusive_group(required=True)
source.add_argument('--initial', action='store_true', help='仅限确认从未发布过清单时使用，启用镜像')
source.add_argument('--previous', type=Path, help='继承当前线上清单的镜像开关')
args = parser.parse_args()

enabled = args.initial
if args.previous:
    try:
        previous = json.loads(args.previous.read_text(encoding='utf-8'), object_pairs_hook=unique_object)
    except (OSError, ValueError):
        parser.error('无法读取或解析当前清单，请重新获取，禁止改用 --initial')
    if not isinstance(previous, dict) or type(previous.get('ossDownloadEnabled')) is not bool:
        parser.error('当前清单必须包含布尔值 ossDownloadEnabled')
    enabled = previous['ossDownloadEnabled']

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

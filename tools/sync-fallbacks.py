# 把 data/*.json 同步成 js/data-fallback.js，供双击打开 index.html（file://，fetch 被拦截）时使用。
# 改完 data 下的 JSON 后运行：python tools/sync-fallbacks.py
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NAMES = ['luna-game-config', 'sample-activities', 'buddy-dialogue']


def main():
    parts = []
    for n in NAMES:
        with open(os.path.join(ROOT, 'data', n + '.json'), encoding='utf-8') as f:
            data = json.load(f)  # 顺便校验 JSON 是否合法
        body = json.dumps(data, ensure_ascii=False, indent=2).replace('\n', '\n  ')
        parts.append('  %s: %s' % (json.dumps(n), body))
    out = (
        '// 本文件由 tools/sync-fallbacks.py 根据 data/*.json 生成，请不要手改。\n'
        '// 作用：file:// 下 fetch 读不到 JSON 时，页面用这份内置演示数据继续运行。\n'
        'const FALLBACK_DATA = {\n' + ',\n'.join(parts) + '\n};\n'
    )
    with open(os.path.join(ROOT, 'js', 'data-fallback.js'), 'w', encoding='utf-8', newline='\n') as f:
        f.write(out)
    print('已生成 js/data-fallback.js（%d 个文件）' % len(NAMES))


if __name__ == '__main__':
    sys.exit(main())

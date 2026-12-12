from pathlib import Path


ROOT = Path(__file__).parent / "sticker"
ANDROID_ROOT = Path(__file__).parent.parent / "app" / "src" / "main" / "assets" / "sticker"
BODY_DIR = ROOT / "body"
EXPRESSION_DIR = ROOT / "expression"
OUTFIT_DIR = ROOT / "outfit"
ACCESSORY_DIR = ROOT / "accessory"

PALETTE = {
    "cream": "#F4E8C9",
    "lavender": "#B7A4E8",
    "mint": "#8CCFB7",
    "peach": "#F3A995",
    "lemon": "#E9CF67",
}

INK = "#473B57"
PAPER = "#FFF9EF"
BLUSH = "#F49BAA"


def svg(content: str, label: str) -> str:
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" role="img" aria-label="{label}">
  <g stroke="{INK}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
    {content}
  </g>
</svg>
'''


def write(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


def write_shared(relative_path: Path, content: str) -> None:
    write(ROOT / relative_path, content)
    write(ANDROID_ROOT / relative_path, content)


def body_shapes(color: str) -> dict[str, str]:
    return {
        "snowball": f'''
          <ellipse cx="60" cy="111" rx="34" ry="5" fill="{INK}" opacity=".10" stroke="none"/>
          <path d="M33 74 Q18 57 28 43 Q37 31 48 42 Q60 31 72 42 Q88 31 94 48 Q101 63 85 76 Q98 87 91 101 Q83 115 60 113 Q36 116 28 101 Q21 88 33 74Z" fill="{color}"/>
          <path d="M37 91 Q60 101 83 91 Q79 108 60 108 Q42 108 37 91Z" fill="{PAPER}" stroke="none"/>
        ''',
        "bunny": f'''
          <ellipse cx="60" cy="111" rx="34" ry="5" fill="{INK}" opacity=".10" stroke="none"/>
          <path d="M43 42 Q28 13 39 8 Q50 6 55 39 Q60 4 73 8 Q84 13 68 43 Q88 48 94 67 Q102 93 83 107 Q70 116 49 111 Q25 106 26 81 Q25 54 43 42Z" fill="{color}"/>
          <path d="M40 25 Q42 18 48 36 M72 35 Q79 18 76 16" fill="none" stroke="{BLUSH}" stroke-width="5"/>
          <path d="M39 91 Q60 101 81 91 Q77 108 60 108 Q43 108 39 91Z" fill="{PAPER}" stroke="none"/>
        ''',
        "cloud": f'''
          <ellipse cx="60" cy="111" rx="36" ry="5" fill="{INK}" opacity=".10" stroke="none"/>
          <path d="M29 91 Q17 89 18 75 Q18 62 31 58 Q30 42 45 38 Q56 24 69 37 Q84 31 91 47 Q105 49 104 64 Q116 70 109 84 Q106 94 94 96 Q82 110 66 105 Q50 115 39 103 Q31 103 29 91Z" fill="{color}"/>
          <path d="M39 87 Q60 97 83 87 Q78 104 61 104 Q44 104 39 87Z" fill="{PAPER}" stroke="none"/>
        ''',
    }


def expression_shapes() -> dict[str, str]:
    return {
        "idle": f'''
          <circle cx="47" cy="59" r="3.2" fill="{INK}" stroke="none"/>
          <circle cx="73" cy="59" r="3.2" fill="{INK}" stroke="none"/>
          <ellipse cx="39" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
          <ellipse cx="81" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
          <path d="M54 70 Q60 76 66 70" fill="none"/>
        ''',
        "happy": f'''
          <path d="M42 59 Q47 52 52 59 M68 59 Q73 52 78 59" fill="none" stroke-width="3.5"/>
          <ellipse cx="39" cy="67" rx="6" ry="4" fill="{BLUSH}" opacity=".85" stroke="none"/>
          <ellipse cx="81" cy="67" rx="6" ry="4" fill="{BLUSH}" opacity=".85" stroke="none"/>
          <path d="M51 69 Q60 82 69 69" fill="none" stroke-width="3.2"/>
        ''',
        "comfort": f'''
          <path d="M42 61 Q47 66 52 61 M68 61 Q73 66 78 61" fill="none" stroke-width="3"/>
          <ellipse cx="39" cy="68" rx="5" ry="3" fill="{BLUSH}" opacity=".65" stroke="none"/>
          <ellipse cx="81" cy="68" rx="5" ry="3" fill="{BLUSH}" opacity=".65" stroke="none"/>
          <path d="M54 76 Q60 72 66 76" fill="none"/>
          <path d="M83 72 Q89 78 84 84 Q80 82 83 72Z" fill="#87CDE0" stroke-width="1.5"/>
        ''',
        "thinking": f'''
          <circle cx="47" cy="60" r="3" fill="{INK}" stroke="none"/>
          <circle cx="73" cy="60" r="3" fill="{INK}" stroke="none"/>
          <path d="M54 74 Q60 70 66 74" fill="none"/>
          <path d="M40 52 Q47 48 53 52 M67 52 Q73 48 80 52" fill="none" stroke-width="2.2"/>
          <circle cx="89" cy="35" r="5" fill="{PAPER}" stroke-width="2"/>
          <circle cx="99" cy="24" r="3" fill="{PAPER}" stroke-width="2"/>
        ''',
        "listening": f'''
          <circle cx="47" cy="59" r="3.4" fill="{INK}" stroke="none"/>
          <circle cx="73" cy="59" r="3.4" fill="{INK}" stroke="none"/>
          <path d="M54 72 Q60 75 66 72" fill="none"/>
          <path d="M30 48 Q24 54 30 60 M90 48 Q96 54 90 60" fill="none" stroke-width="2"/>
        ''',
        "speaking": f'''
          <circle cx="47" cy="59" r="3.4" fill="{INK}" stroke="none"/>
          <circle cx="73" cy="59" r="3.4" fill="{INK}" stroke="none"/>
          <ellipse cx="60" cy="73" rx="5" ry="6" fill="{INK}" stroke="none"/>
          <ellipse cx="39" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
          <ellipse cx="81" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
        ''',
        "excited": f'''
          <path d="M47 50 L50 56 L57 57 L52 62 L53 69 L47 66 L41 69 L42 62 L37 57 L44 56Z" fill="{PAPER}"/>
          <path d="M73 50 L76 56 L83 57 L78 62 L79 69 L73 66 L67 69 L68 62 L63 57 L70 56Z" fill="{PAPER}"/>
          <ellipse cx="39" cy="70" rx="6" ry="4" fill="{BLUSH}" opacity=".85" stroke="none"/>
          <ellipse cx="81" cy="70" rx="6" ry="4" fill="{BLUSH}" opacity=".85" stroke="none"/>
          <path d="M50 70 Q60 84 70 70" fill="none" stroke-width="3.2"/>
        ''',
        "sleepy": f'''
          <path d="M40 60 Q47 67 54 60 M66 60 Q73 67 80 60" fill="none"/>
          <path d="M54 74 Q60 71 66 74" fill="none"/>
          <circle cx="91" cy="37" r="3" fill="{PAPER}" stroke="none"/>
          <path d="M96 30 L104 30 L97 37 L104 37" fill="none" stroke-width="2"/>
        ''',
        "blink": f'''
          <path d="M41 60 Q47 65 53 60 M67 60 Q73 65 79 60" fill="none"/>
          <ellipse cx="39" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
          <ellipse cx="81" cy="67" rx="5" ry="3" fill="{BLUSH}" opacity=".75" stroke="none"/>
          <path d="M54 71 Q60 76 66 71" fill="none"/>
        ''',
    }


def outfit_shapes() -> dict[str, str]:
    return {
        "moon_cape": f'''
          <path d="M34 77 Q60 87 86 77 L92 104 Q61 117 28 104Z" fill="#59658D"/>
          <path d="M43 83 Q60 89 77 83" fill="none" stroke="#D7D9F4" stroke-width="2"/>
          <path d="M75 91 l2 5 5 1 -5 2 -2 5 -2 -5 -5 -2 5 -1Z" fill="#F5D66E" stroke-width="1"/>
        ''',
        "coach_hoodie": f'''
          <path d="M39 78 Q60 88 81 78 L91 105 Q61 116 29 105Z" fill="#7CA99A"/>
          <path d="M49 82 Q60 91 71 82 M60 90 V104" fill="none" stroke="#DDF3E7" stroke-width="2.2"/>
          <path d="M52 98 Q60 94 68 98 Q66 106 60 106 Q54 106 52 98Z" fill="#FFF9EF" stroke-width="1.5"/>
        ''',
        "picnic_overalls": f'''
          <path d="M36 78 Q60 86 84 78 L90 106 Q60 116 30 106Z" fill="#D98D78"/>
          <path d="M43 81 L46 72 M77 81 L74 72" fill="none" stroke="#F8D7B8" stroke-width="5"/>
          <path d="M48 87 Q60 92 72 87 L72 102 Q60 106 48 102Z" fill="#F4C99A" stroke-width="2"/>
          <circle cx="60" cy="95" r="3" fill="#F7E6B0" stroke-width="1"/>
        ''',
    }


def accessory_shapes() -> dict[str, str]:
    return {
        "star_clip": f'''
          <path d="M83 28 l3.5 7.5 8 1 -6 5.5 1.5 8 -7 -4 -7 4 1.5 -8 -6 -5.5 8 -1Z" fill="#F5D66E" stroke-width="2"/>
        ''',
        "round_glasses": f'''
          <circle cx="47" cy="60" r="9" fill="none" stroke="{INK}" stroke-width="2.5"/>
          <circle cx="73" cy="60" r="9" fill="none" stroke="{INK}" stroke-width="2.5"/>
          <path d="M56 60 Q60 57 64 60 M38 58 L32 56 M82 58 L88 56" fill="none" stroke-width="2.2"/>
        ''',
        "scarf": f'''
          <path d="M36 76 Q60 86 84 76 L82 84 Q60 94 38 84Z" fill="#E78291"/>
          <path d="M72 82 L84 84 L81 103 L70 101Z" fill="#E78291"/>
          <path d="M42 80 Q60 87 78 80" fill="none" stroke="#F9D7D0" stroke-width="2"/>
        ''',
    }


def main() -> None:
    for key, color in PALETTE.items():
        for body, shapes in body_shapes(color).items():
            write_shared(Path("body") / f"{body}_{key}.svg", svg(shapes, f"{body} body {key}"))

    for name, shapes in expression_shapes().items():
        write_shared(Path("expression") / f"{name}.svg", svg(shapes, f"{name} expression"))
    for name, shapes in outfit_shapes().items():
        write_shared(Path("outfit") / f"{name}.svg", svg(shapes, f"{name} outfit"))
    for name, shapes in accessory_shapes().items():
        write_shared(Path("accessory") / f"{name}.svg", svg(shapes, f"{name} accessory"))

    color_labels = {
        "cream": "奶油白",
        "lavender": "薰衣草紫",
        "mint": "薄荷绿",
        "peach": "蜜桃粉",
        "lemon": "柠檬黄",
    }
    body_labels = {"snowball": "糯米团", "bunny": "兔兔团", "cloud": "云朵团"}
    expression_labels = {
        "idle": "待机", "happy": "开心", "comfort": "安慰", "thinking": "思考",
        "listening": "聆听", "speaking": "说话", "excited": "加油", "sleepy": "困倦"
    }
    outfit_labels = {"moon_cape": "月夜披风", "coach_hoodie": "教练卫衣", "picnic_overalls": "野餐背带裤"}
    accessory_labels = {"star_clip": "星星发夹", "round_glasses": "圆框眼镜", "scarf": "围巾"}
    colors = "".join(f'<option value="{key}">{label}</option>' for key, label in color_labels.items())
    bodies = "".join(f'<option value="{key}">{label}</option>' for key, label in body_labels.items())
    expressions = "".join(f'<option value="{key}">{label}</option>' for key, label in expression_labels.items())
    outfits = "".join(f'<option value="{key}">{label}</option>' for key, label in outfit_labels.items())
    accessories = "".join(f'<option value="{key}">{label}</option>' for key, label in accessory_labels.items())
    html = f'''<!doctype html>
<html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>暖游搭子贴纸定制预览</title>
<style>
*{{box-sizing:border-box}} body{{margin:0;background:#f5f0fb;color:#473b57;font:16px system-ui,sans-serif}}
main{{max-width:820px;margin:0 auto;padding:28px}} h1{{font-size:24px;margin:0 0 8px}} p{{margin:0 0 20px;color:#706781}}
.card{{display:grid;grid-template-columns:minmax(220px,1fr) minmax(260px,1fr);gap:24px;background:#fffdf9;border:1px solid #e9e0f4;border-radius:24px;padding:24px;box-shadow:0 12px 35px #5a457018}}
.stage{{min-height:310px;display:grid;place-items:center;background:linear-gradient(145deg,#f8f3ff,#fff8ec);border-radius:18px;position:relative;overflow:hidden}}
.stage img{{position:absolute;width:min(92%,300px);height:auto;image-rendering:auto}} .controls{{display:grid;gap:12px;align-content:center}}
label{{font-size:13px;font-weight:650;display:grid;gap:5px}} select{{height:42px;border:1px solid #d8cde8;border-radius:10px;padding:0 10px;background:white;color:inherit;font:inherit}}
.counts{{font-size:12px;color:#75698b;line-height:1.7;margin-top:14px}} @media(max-width:600px){{main{{padding:16px}}.card{{grid-template-columns:1fr;padding:16px;gap:14px}}.stage{{min-height:260px}}}}
</style>
<main><h1>贴纸角色定制预览</h1><p>身体、表情、服装和配件是独立 SVG 图层，可逐项组合并保存选择。</p>
<section class="card"><div class="stage" aria-label="角色组合预览">
<img id="body" alt="角色身体"><img id="outfit" alt="服装"><img id="expression" alt="表情"><img id="accessory" alt="配件">
</div><div class="controls">
<label>身体轮廓<select id="bodySelect">{bodies}</select></label>
<label>底色<select id="colorSelect">{colors}</select></label>
<label>表情<select id="expressionSelect">{expressions}</select></label>
<label>服装<select id="outfitSelect">{outfits}</select></label>
<label>配件<select id="accessorySelect">{accessories}</select></label>
<div class="counts">资源规格：3 种轮廓 × 5 色、8 种表情、3 套服装、3 个配件。<br>资源均为本次原创 SVG 图层。</div>
</div></section></main>
<script>
const root='';
function update(){{
 const body=document.querySelector('#bodySelect').value;
 const color=document.querySelector('#colorSelect').value;
 document.querySelector('#body').src=root+'body/'+body+'_'+color+'.svg';
 for(const layer of ['expression','outfit','accessory']){{
   document.querySelector('#'+layer).src=root+layer+'/'+document.querySelector('#'+layer+'Select').value+'.svg';
 }}
}}
document.querySelectorAll('select').forEach(select=>select.addEventListener('change',update));update();
</script></html>'''
    write(ROOT / "preview.html", html)
    write(ANDROID_ROOT / "preview.html", html)

    readme = """# 贴纸角色分层素材

由 `generate_sticker_assets.py` 生成的独立 SVG 图层。

- `body/`：糯米团、兔兔团、云朵团各 5 色，共 15 个底层。
- `expression/`：待机、开心、安慰、思考、聆听、说话、加油、困倦，共 8 个表情覆盖层；眨眼层由程序短暂叠加。
- `outfit/`：月夜披风、教练卫衣、野餐背带裤，共 3 套服装层。
- `accessory/`：星星发夹、圆框眼镜、围巾，共 3 个配件层。
- `catalog.json`：Android 启动时加载的轮廓、颜色、表情、服装和配件运行时配置。
- `preview.html`：浏览器本地组合预览，直接双击该文件即可加载同目录下的图层。

各层统一使用 120×120 viewBox。Android 侧从 `catalog.json` 加载部件 ID 和显示标签并保存选择，按 body → outfit → expression → accessory 叠放。选择颜色时使用对应的 `body/<shape>_<color>.svg`。

分层素材是新增的通用陪伴角色设计，没有使用游戏角色、截图或第三方图形资源。
"""
    write_shared(Path("README.md"), readme)

    manifest = {
        "_meta": {
            "usage": "runtime-config",
            "note": "Sticker option IDs and labels are loaded by StickerCatalog at Android startup.",
        },
        "viewBox": "0 0 120 120",
        "layerOrder": ["body", "outfit", "expression", "accessory"],
        "options": {
            "body": [{"id": key, "label": label} for key, label in body_labels.items()],
            "color": [{"id": key, "label": label, "hex": PALETTE[key]} for key, label in color_labels.items()],
            "expression": [{"id": key, "label": label} for key, label in expression_labels.items()],
            "outfit": [{"id": key, "label": label} for key, label in outfit_labels.items()],
            "accessory": [{"id": key, "label": label} for key, label in accessory_labels.items()],
        },
    }
    import json
    write_shared(Path("catalog.json"), json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")


if __name__ == "__main__":
    main()

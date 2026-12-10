# 贴纸角色分层素材

由 `generate_sticker_assets.py` 生成的独立 SVG 图层。

- `body/`：糯米团、兔兔团、云朵团各 5 色，共 15 个底层。
- `expression/`：待机、开心、安慰、思考，共 4 个表情覆盖层。
- `outfit/`：月夜披风、教练卫衣、野餐背带裤，共 3 套服装层。
- `accessory/`：星星发夹、圆框眼镜、围巾，共 3 个配件层。
- `legacy/`：旧分支雪人、小猫、小狐狸的待机/庆祝/安慰完整 SVG，共 9 个预设素材。
- `catalog.json`：Android 启动时加载的轮廓、颜色、表情、服装和配件运行时配置。
- `preview.html`：浏览器本地组合预览，直接双击该文件即可加载同目录下的图层。

各层统一使用 120×120 viewBox。Android 侧从 `catalog.json` 加载部件 ID 和显示标签并保存选择，按 body → outfit → expression → accessory 叠放。选择颜色时使用对应的 `body/<shape>_<color>.svg`。

分层素材是新增原创的通用陪伴角色设计，没有使用游戏角色、截图或第三方图形资源。`legacy/` 是从本项目旧分支原样复制的 9 个既有 SVG 预设，用于保留已有角色。

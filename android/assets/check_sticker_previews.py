from hashlib import sha256
from pathlib import Path


project_root = Path(__file__).resolve().parents[1]
source = project_root / "assets" / "sticker" / "preview.html"
android_asset = project_root / "app" / "src" / "main" / "assets" / "sticker" / "preview.html"

source_hash = sha256(source.read_bytes()).hexdigest()
android_hash = sha256(android_asset.read_bytes()).hexdigest()
if source_hash != android_hash:
    raise SystemExit(f"Sticker previews differ: {source_hash} != {android_hash}")

print(f"Sticker previews match: {source_hash}")

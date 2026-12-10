#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Offline test harness for the WarmPlay Buddy Android draft.
No JDK / Gradle / Android SDK required. Three layers:
  A. Structural validation (XML / JSON / SVG well-formedness + counts)
  B. Cross-reference integrity (asset ids, manifest classes, catalog)
  C. Domain-logic behaviour tests (faithful Python ports of the pure Kotlin)
"""
import json, re, sys, glob, os
from pathlib import Path
from xml.etree import ElementTree as ET
from datetime import datetime, date, time, timedelta

ROOT = Path(__file__).resolve().parent
APP = ROOT / "app" / "src" / "main"
ASSETS = APP / "assets"
JAVA = APP / "java" / "com" / "warmplaybuddy"

PASS, FAIL, WARN = [], [], []
def ok(name, detail=""):   PASS.append((name, detail));  print(f"[PASS] {name}" + (f" :: {detail}" if detail else ""))
def bad(name, detail=""):  FAIL.append((name, detail));  print(f"[FAIL] {name}" + (f" :: {detail}" if detail else ""))
def warn(name, detail=""): WARN.append((name, detail)); print(f"[WARN] {name}" + (f" :: {detail}" if detail else ""))
def check(name, cond, detail=""):
    (ok if cond else bad)(name, detail)
    return cond

print("=" * 78)
print("A. STRUCTURAL VALIDATION")
print("=" * 78)

# --- Manifest XML ---
manifest = APP / "AndroidManifest.xml"
try:
    mroot = ET.parse(manifest).getroot()
    check("AndroidManifest.xml well-formed", mroot.tag == "manifest")
except Exception as e:
    bad("AndroidManifest.xml well-formed", str(e))

# --- JSON files ---
for jf in sorted(ASSETS.rglob("*.json")) + [ROOT / "app" / "src" / "main" / "assets" / "sticker" / "catalog.json"]:
    try:
        json.loads(jf.read_text(encoding="utf-8"))
        ok(f"JSON parse: {jf.relative_to(ROOT)}")
    except Exception as e:
        bad(f"JSON parse: {jf.relative_to(ROOT)}", str(e))

# --- SVG files ---
svgs = sorted(ASSETS.rglob("*.svg"))
svg_errors = []
for s in svgs:
    try:
        r = ET.parse(s).getroot()
        if not r.tag.lower().endswith("svg"):
            svg_errors.append(f"{s.name}: root={r.tag}")
    except Exception as e:
        svg_errors.append(f"{s.name}: {e}")
check(f"SVG well-formed ({len(svgs)} files)", not svg_errors, "; ".join(svg_errors[:5]))

# --- SVG category counts (only under app assets sticker dir) ---
sticker = ASSETS / "sticker"
counts = {d: len(list((sticker / d).glob("*.svg"))) for d in ["body", "expression", "outfit", "accessory", "legacy"]}
check("SVG category counts 15/4/3/3/9", counts == {"body": 15, "expression": 4, "outfit": 3, "accessory": 3, "legacy": 9}, str(counts))

print()
print("=" * 78)
print("B. CROSS-REFERENCE INTEGRITY")
print("=" * 78)

cat = json.loads((sticker / "catalog.json").read_text(encoding="utf-8"))
opt = cat["options"]
bodies = [o["id"] for o in opt["body"]]
colors = [o["id"] for o in opt["color"]]
expressions = [o["id"] for o in opt["expression"]]
outfits = [o["id"] for o in opt["outfit"]]
accessories = [o["id"] for o in opt["accessory"]]

expected_body = {f"{b}_{c}.svg" for b in bodies for c in colors}
actual_body = {p.name for p in (sticker / "body").glob("*.svg")}
check("catalog body×color -> body assets", expected_body == actual_body,
      f"missing={sorted(expected_body-actual_body)} extra={sorted(actual_body-expected_body)}")

for d, ids in [("expression", expressions), ("outfit", outfits), ("accessory", accessories)]:
    exp = {f"{i}.svg" for i in ids}
    act = {p.name for p in (sticker / d).glob("*.svg")}
    check(f"catalog {d} -> assets", exp == act, f"missing={sorted(exp-act)} extra={sorted(act-exp)}")

# Kotlin StickerCatalog.kt ids vs catalog.json
sc = (JAVA / "domain" / "StickerCatalog.kt").read_text(encoding="utf-8")
def kt_ids(block_name):
    m = re.search(rf"val {block_name} = listOf\((.*?)\n    \)", sc, re.S)
    return re.findall(r'StickerOption\("([^"]+)"', m.group(1)) if m else []
for block, ref in [("bodies", bodies), ("colors", colors), ("expressions", expressions),
                   ("outfits", outfits), ("accessories", accessories)]:
    ids = kt_ids(block)
    check(f"StickerCatalog.kt {block} matches catalog.json", ids == ref, f"kt={ids} json={ref}")

# Manifest component classes must exist in Kotlin sources
kt_sources = "\n".join(p.read_text(encoding="utf-8") for p in JAVA.rglob("*.kt"))
comps = []
for node in mroot.find("application"):
    if node.tag in ("activity", "service", "receiver"):
        comps.append(node.attrib.get("{http://schemas.android.com/apk/res/android}name", ""))
missing_comps = [c for c in comps if c and not re.search(rf"\bclass {re.escape(c.lstrip('.'))}\b", kt_sources)]
check("Manifest components have Kotlin classes", not missing_comps, f"missing={missing_comps}")

# Permissions used in code are declared
code_perms = set(re.findall(r'Manifest\.permission\.([A-Z_]+)', kt_sources))
declared = {p.split(".")[-1] for p in re.findall(r'android:name="(android\.permission\.[^"]+)"', manifest.read_text(encoding="utf-8"))}
undeclared = sorted(code_perms - declared)
check("Runtime permissions declared in manifest", not undeclared, f"undeclared={undeclared}")

# Gradle wrapper presence
has_wrapper = (ROOT / "gradlew").exists() or (ROOT / "gradlew.bat").exists()
warn("Gradle wrapper", "present" if has_wrapper else "MISSING - cannot build without installing Gradle")

print()
print("=" * 78)
print("C. DOMAIN LOGIC BEHAVIOUR TESTS (Python ports of pure Kotlin)")
print("=" * 78)

# ---------------- ResultDetector port ----------------
class ResultDetector:
    def __init__(self, win=None, lose=None):
        self.win = win or ["胜利","挑战成功","通关成功","恭喜通关"]
        self.lose = lose or ["挑战失败","闯关失败","未通关","失败"]
        self.emitted = set()
    @staticmethod
    def norm(v): return re.sub(r'\s+', '', v).lower()
    def detect(self, sid, text, confident=True):
        if not sid.strip() or not confident: return None
        t = self.norm(text)
        w = next((k for k in self.win if self.norm(k) in t), None)
        l = next((k for k in self.lose if self.norm(k) in t), None)
        if (w is None) == (l is None): return None
        result = "WIN" if w else "LOSE"
        kw = w or l
        if (sid, result) in self.emitted: return None
        self.emitted.add((sid, result))
        return (sid, result, kw)
    def begin_session(self, sid):
        self.emitted = {p for p in self.emitted if p[0] == sid}

d = ResultDetector()
check("detect WIN keyword", d.detect("s1","恭喜通关") == ("s1","WIN","恭喜通关"))
check("detect LOSE keyword", d.detect("s1","挑战失败") == ("s1","LOSE","挑战失败"))
check("dedup same session+result", d.detect("s1","胜利") is None)
check("beginSession keeps current session only", (d.begin_session("s1"), d.detect("s1","通关成功"))[1] is None)
d2 = ResultDetector()
check("conflicting win+lose text suppressed", d2.detect("s2","胜利 挑战失败") is None)
check("blank session rejected", d2.detect("  ","胜利") is None)
check("not confident rejected", d2.detect("s3","胜利",False) is None)
check("whitespace-normalized match", d2.detect("s3","胜  利") == ("s3","WIN","胜利"))

# ---------------- PersonaRules port ----------------
TONES = {"GENTLE":("gentle","温柔鼓励"),"COACH":("calm","干脆教练"),"ROAST":("sarcastic","吐槽陪玩")}
legacy_map = {"gentle":"GENTLE","calm":"COACH","sarcastic":"ROAST","energetic":"GENTLE"}
tone_phrases = {"GENTLE":["温柔一点","温柔点","温柔版","温柔模式"],
                "COACH":["教练模式","严格点","严格一点","严格版"],
                "ROAST":["吐槽一下","吐槽一点","吐槽模式","吐槽版"]}
persist_phrases = ["以后","设为默认","设成默认"]
reset_phrases = ["换回默认"]
mood_phrases = ["有点烦","好烦","有点累","好累","心情不好"]

def parse_tone_command(inp):
    t = re.sub(r'\s+','',inp or "")
    if not t: return ("EMPTY",None,False)
    matching = [k for k,v in tone_phrases.items() if any(p in t for p in v)]
    reset = any(p in t for p in reset_phrases)
    persist = any(p in t for p in persist_phrases)
    if len(matching) + (1 if reset else 0) > 1: return ("AMBIGUOUS",None,False)
    if matching: return ("CHANGE_TONE",matching[0],persist)
    if reset: return ("RESET_TO_DEFAULT",None,False)
    if any(p in t for p in mood_phrases): return ("MOOD",None,False)
    return ("UNKNOWN",None,False)

check("tone cmd empty", parse_tone_command("") == ("EMPTY",None,False))
check("tone cmd change", parse_tone_command("温柔一点") == ("CHANGE_TONE","GENTLE",False))
check("tone cmd persist", parse_tone_command("以后教练模式") == ("CHANGE_TONE","COACH",True))
check("tone cmd ambiguous", parse_tone_command("温柔一点 严格点")[0] == "AMBIGUOUS")
check("tone cmd reset+tone ambiguous", parse_tone_command("换回默认 吐槽一下")[0] == "AMBIGUOUS")
check("tone cmd reset", parse_tone_command("换回默认") == ("RESET_TO_DEFAULT",None,False))
check("tone cmd mood", parse_tone_command("我好烦") == ("MOOD",None,False))
check("tone cmd unknown", parse_tone_command("随便") == ("UNKNOWN",None,False))
check("legacy style map", legacy_map["energetic"] == "GENTLE" and legacy_map["sarcastic"] == "ROAST")

warn("Persona body ids vs sticker ids",
     f"Persona.supportedBodies/avatars={{snowman,cat,fox}} but sticker assets/catalog={{snowball,bunny,cloud}} - two divergent id spaces")

# ---------------- ItemCoach port ----------------
FEW,SOME,MANY = "FEW","SOME","MANY"
AVAIL,SPENT,UNKNOWN = "AVAILABLE","SPENT","UNKNOWN"
AVAIL_ALL = dict(addTime=AVAIL, directionGuide=AVAIL, magnet=AVAIL, growBlackHole=AVAIL)

def advise(sit, stocks=None, threshold=30):
    stocks = stocks or AVAIL_ALL
    urgent = sit.get("timeCritical")
    if urgent is None and sit.get("secondsLeft") is not None:
        urgent = sit["secondsLeft"] <= threshold
    def can(item): return stocks.get(item, UNKNOWN) != SPENT
    if urgent == True and sit.get("remainingTargets")==FEW and can("addTime"):
        return (1,"USE_ITEM","addTime",stocks["addTime"])
    if (sit.get("cannotFindTargets")==True or (urgent==True and sit.get("remainingTargets")==FEW)) and can("directionGuide"):
        return (2,"USE_ITEM","directionGuide",stocks["directionGuide"])
    if (sit.get("smallTargetsScattered")==True or (sit.get("timeAtMostHalf")==True and sit.get("remainingTargets")==MANY)) and can("magnet"):
        return (3,"USE_ITEM","magnet",stocks["magnet"])
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea")==True and can("growBlackHole"):
        return (4,"USE_ITEM","growBlackHole",stocks["growBlackHole"])
    if sit.get("remainingTargets") is None and urgent==True:
        return (5,"ASK_FOR_DETAIL","REMAINING_TARGETS",None)
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea") is None and can("growBlackHole"):
        return (5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA",None)
    return (6,"GENERAL_TIP",None,None)

check("rule1 urgent+few -> addTime", advise({"timeCritical":True,"remainingTargets":FEW})[:3] == (1,"USE_ITEM","addTime"))
check("rule2 cannotFind -> directionGuide", advise({"cannotFindTargets":True})[:3] == (2,"USE_ITEM","directionGuide"))
check("rule2 urgent+few when addTime spent", advise({"timeCritical":True,"remainingTargets":FEW}, dict(AVAIL_ALL, addTime=SPENT))[:3] == (2,"USE_ITEM","directionGuide"))
check("rule3 scattered -> magnet", advise({"smallTargetsScattered":True})[:3] == (3,"USE_ITEM","magnet"))
check("rule3 half-time+many -> magnet", advise({"timeAtMostHalf":True,"remainingTargets":MANY})[:3] == (3,"USE_ITEM","magnet"))
check("rule4 large+growth -> growBlackHole", advise({"largeTargetNearby":True,"growthCanClearArea":True})[:3] == (4,"USE_ITEM","growBlackHole"))
check("rule5 urgent unknown targets -> ask detail", advise({"timeCritical":True})[:3] == (5,"ASK_FOR_DETAIL","REMAINING_TARGETS"))
check("rule5 large unknown growth -> ask detail", advise({"largeTargetNearby":True})[:3] == (5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA"))
check("rule6 fallback", advise({})[:3] == (6,"GENERAL_TIP",None))
check("secondsLeft<=30 implies urgent", advise({"secondsLeft":25,"remainingTargets":FEW})[:3] == (1,"USE_ITEM","addTime"))
check("secondsLeft>30 not urgent", advise({"secondsLeft":45,"remainingTargets":FEW})[:3] == (6,"GENERAL_TIP",None))
check("spent item skipped", advise({"largeTargetNearby":True,"growthCanClearArea":True}, dict(AVAIL_ALL, growBlackHole=SPENT))[:3] == (6,"GENERAL_TIP",None))
check("unknown stock still usable (conditional wording)", advise({"smallTargetsScattered":True}, dict(AVAIL_ALL, magnet=UNKNOWN))[3] == UNKNOWN)
# priority check: rule1 beats rule2
check("priority rule1 before rule2", advise({"timeCritical":True,"remainingTargets":FEW,"cannotFindTargets":True})[0] == 1)

# ---------------- ReminderRules port ----------------
def next_occurrence(rule, now):
    if not rule["enabled"]: return None
    today = now.replace(hour=rule["hour"], minute=0, second=0, microsecond=0)
    return today if today > now else today + timedelta(days=1)

def should_deliver(rule, state, now):
    if not rule["enabled"] or state.get("completedOn")==now.date(): return False
    su = state.get("snoozeUntil")
    if su and now < su: return False
    if su is None and state.get("deliveredAt") and state["deliveredAt"].date()==now.date(): return False
    return now.time() >= time(rule["hour"],0)

rule = {"enabled":True,"hour":9}
now = datetime(2026,12,9,8,0)
check("nextOccurrence later today", next_occurrence(rule,now) == datetime(2026,12,9,9,0))
check("nextOccurrence tomorrow when passed", next_occurrence(rule,datetime(2026,12,9,10,0)) == datetime(2026,12,10,9,0))
check("nextOccurrence disabled -> None", next_occurrence({"enabled":False,"hour":9},now) is None)
check("shouldDeliver before time -> False", should_deliver(rule,{},now) is False)
check("shouldDeliver after time -> True", should_deliver(rule,{},datetime(2026,12,9,9,30)) is True)
check("shouldDeliver completed today -> False", should_deliver(rule,{"completedOn":date(2026,12,9)},datetime(2026,12,9,9,30)) is False)
check("shouldDeliver snoozed -> False", should_deliver(rule,{"snoozeUntil":datetime(2026,12,9,10,0)},datetime(2026,12,9,9,30)) is False)
check("shouldDeliver snooze expired -> True", should_deliver(rule,{"snoozeUntil":datetime(2026,12,9,10,0)},datetime(2026,12,9,10,5)) is True)
check("shouldDeliver delivered today no snooze -> False", should_deliver(rule,{"deliveredAt":datetime(2026,12,9,9,0)},datetime(2026,12,9,9,30)) is False)

warn("ReminderRules.kt dead code", "ReminderRules/ReminderState are never called by the app; ReminderScheduler re-implements scheduling with SharedPreferences")

# ---------------- StickerCatalog normalize + asset paths ----------------
def normalize_sel(s):
    return {"body": s["body"] if s["body"] in bodies else bodies[0],
            "color": s["color"] if s["color"] in colors else colors[1],
            "expression": s["expression"] if s["expression"] in expressions else expressions[0],
            "outfit": s["outfit"] if s["outfit"] in outfits else outfits[0],
            "accessory": s["accessory"] if s["accessory"] in accessories else accessories[0]}
check("sticker normalize invalid -> defaults", normalize_sel({"body":"xx","color":"yy","expression":"zz","outfit":"qq","accessory":"ww"}) ==
      {"body":"snowball","color":"lavender","expression":"idle","outfit":"moon_cape","accessory":"star_clip"})
check("sticker normalize valid preserved", normalize_sel({"body":"bunny","color":"mint","expression":"happy","outfit":"coach_hoodie","accessory":"scarf"})["body"] == "bunny")
# every normalized combination resolves to real assets
missing_assets=[]
for b in bodies:
    for c in colors:
        if not (sticker/"body"/f"{b}_{c}.svg").exists(): missing_assets.append(f"body/{b}_{c}")
for e in expressions:
    if not (sticker/"expression"/f"{e}.svg").exists(): missing_assets.append(f"expression/{e}")
for o in outfits:
    if not (sticker/"outfit"/f"{o}.svg").exists(): missing_assets.append(f"outfit/{o}")
for a in accessories:
    if not (sticker/"accessory"/f"{a}.svg").exists(): missing_assets.append(f"accessory/{a}")
check("all sticker combinations have assets", not missing_assets, str(missing_assets[:8]))

# ---------------- LineGenerator template coverage ----------------
lg = (JAVA/"domain"/"LineGenerator.kt").read_text(encoding="utf-8")
tone_blocks = ["Tone.GENTLE","Tone.COACH","Tone.ROAST"]
event_blocks = ["LineEventType.WIN","LineEventType.LOSE","LineEventType.REMINDER","LineEventType.CHAT"]
missing_tpl = [f"{t}/{e}" for t in tone_blocks for e in event_blocks if f"{t} to mapOf(" not in lg and e not in lg]
# structural check: count tone sections in templates map
tpl_section = lg.split("private val templates = mapOf(")[1].split("private val chatTemplates")[0]
check("LineGenerator templates has 3 tones", all(f"{t} to mapOf(" in tpl_section for t in tone_blocks))
check("LineGenerator chatTemplates has 3 tones", lg.count("ChatTopic.START_PLAYING to listOf(") == 3)
warn("LineGenerator placeholder coverage",
     "chatTemplates entries do not use {call}/{name} placeholders except gentle START_PLAYING; templates use {call},{title},{catchphrase}")

# ---------------- Keyword config vs defaults ----------------
kw = json.loads((ASSETS/"result-keywords.json").read_text(encoding="utf-8"))
det_src = (JAVA/"domain"/"ResultDetector.kt").read_text(encoding="utf-8")
win_default = re.search(r'val win: List<String> = listOf\((.*?)\)', det_src).group(1)
check("result-keywords.json win matches ResultDetector defaults", all(k.strip('" ') in kw["win"] for k in win_default.split(",")))
check("result-keywords.json status pending-calibration", kw["status"] == "pending-calibration", kw["status"])

warn("sessionId dedup scope", "CompanionService.sessionId is a single UUID created once in the Service; beginSession() is never called, so only ONE win and ONE lose can ever be emitted per service lifetime (per-app-process), not per game round")

print()
print("=" * 78)
print(f"SUMMARY: PASS={len(PASS)}  FAIL={len(FAIL)}  WARN={len(WARN)}")
print("=" * 78)
if FAIL:
    print("FAILURES:")
    for n,d in FAIL: print(f"  - {n}: {d}")
if WARN:
    print("WARNINGS:")
    for n,d in WARN: print(f"  - {n}: {d}")
sys.exit(1 if FAIL else 0)

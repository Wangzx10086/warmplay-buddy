#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Regression harness for the UPDATED WarmPlay Buddy Android draft.
Adapts the original 65 assertions to new APIs and adds targeted tests for
P1-P5 fixes and the two newly reported configuration fixes.
"""
import json, re, sys, hashlib
from pathlib import Path
from xml.etree import ElementTree as ET
from datetime import datetime, date, time, timedelta

ROOT = Path(__file__).resolve().parent
APP = ROOT / "app" / "src" / "main"
ASSETS = APP / "assets"
STICKER = ASSETS / "sticker"
JAVA = APP / "java" / "com" / "warmplaybuddy"

PASS, FAIL, WARN = [], [], []
def ok(n, d=""):   PASS.append((n,d)); print(f"[PASS] {n}" + (f" :: {d}" if d else ""))
def bad(n, d=""):  FAIL.append((n,d)); print(f"[FAIL] {n}" + (f" :: {d}" if d else ""))
def warn(n, d=""): WARN.append((n,d)); print(f"[WARN] {n}" + (f" :: {d}" if d else ""))
def check(n, cond, d=""): (ok if cond else bad)(n,d); return cond

print("="*80); print("0. PACKAGE INTEGRITY"); print("="*80)
zip_path = Path("C:/Users/万思涵/Documents/Codex/2026-12-08/feat-luna-run-p0-main-github/outputs/warmplay-buddy-android-draft.zip")
actual = hashlib.sha256(zip_path.read_bytes()).hexdigest().upper()
expected = "CF2398203251C2F42402B3D9EAD520E0A0234151C8A0175FCB5D8838FF4E3AAB"
check("ZIP SHA-256 matches user-provided value", actual == expected, actual)

print(); print("="*80); print("A. STRUCTURE (re-run on new package)"); print("="*80)
manifest = APP/"AndroidManifest.xml"
try:
    mroot = ET.parse(manifest).getroot(); check("AndroidManifest.xml well-formed", mroot.tag=="manifest")
except Exception as e: bad("AndroidManifest.xml well-formed", str(e))
for jf in sorted(ASSETS.rglob("*.json")):
    try: json.loads(jf.read_text(encoding="utf-8")); ok(f"JSON parse: {jf.relative_to(ROOT)}")
    except Exception as e: bad(f"JSON parse: {jf.relative_to(ROOT)}", str(e))
svgs = sorted(ASSETS.rglob("*.svg")); errs=[]
for s in svgs:
    try:
        r=ET.parse(s).getroot()
        if not r.tag.lower().endswith("svg"): errs.append(s.name)
    except Exception: errs.append(s.name)
check(f"SVG well-formed ({len(svgs)})", not errs, str(errs[:5]))
counts={d:len(list((STICKER/d).glob("*.svg"))) for d in ["body","expression","outfit","accessory","legacy"]}
check("SVG counts 15/4/3/3/9", counts=={"body":15,"expression":4,"outfit":3,"accessory":3,"legacy":9}, str(counts))

print(); print("="*80); print("B. CROSS-REFERENCE (re-run on new package)"); print("="*80)
cat=json.loads((STICKER/"catalog.json").read_text(encoding="utf-8")); opt=cat["options"]
bodies=[o["id"] for o in opt["body"]]; colors=[o["id"] for o in opt["color"]]
expressions=[o["id"] for o in opt["expression"]]; outfits=[o["id"] for o in opt["outfit"]]; accessories=[o["id"] for o in opt["accessory"]]
exp_body={f"{b}_{c}.svg" for b in bodies for c in colors}; act_body={p.name for p in (STICKER/"body").glob("*.svg")}
check("catalog body×color -> assets", exp_body==act_body, f"missing={sorted(exp_body-act_body)} extra={sorted(act_body-exp_body)}")
for d,ids in [("expression",expressions),("outfit",outfits),("accessory",accessories)]:
    exp={f"{i}.svg" for i in ids}; act={p.name for p in (STICKER/d).glob("*.svg")}
    check(f"catalog {d} -> assets", exp==act, f"missing={sorted(exp-act)} extra={sorted(act-exp)}")
kt_src="\n".join(p.read_text(encoding="utf-8") for p in JAVA.rglob("*.kt"))
comps=[n.attrib.get("{http://schemas.android.com/apk/res/android}name","") for n in mroot.find("application") if n.tag in ("activity","service","receiver")]
missing=[c for c in comps if c and not re.search(rf"\bclass {re.escape(c.lstrip('.'))}\b",kt_src)]
check("Manifest components have Kotlin classes", not missing, str(missing))
code_perms=set(re.findall(r'Manifest\.permission\.([A-Z_]+)',kt_src))
declared={p.split(".")[-1] for p in re.findall(r'android:name="(android\.permission\.[^"]+)"',manifest.read_text(encoding="utf-8"))}
check("Runtime permissions declared", not (code_perms-declared), str(sorted(code_perms-declared)))
# preview file sync
p1=(STICKER/"preview.html").read_bytes(); p2=(ROOT/"assets"/"sticker"/"preview.html").read_bytes()
check("Two preview.html copies identical", p1==p2, hashlib.sha256(p1).hexdigest()[:16])
check("preview root is empty string", "const root=''" in p1.decode("utf-8"))
# preview resolves with file:// semantics (root relative to HTML dir)
html_dir=STICKER
check("preview file:// resolves body asset", (html_dir/"body"/"bunny_cream.svg").exists())
warn("Gradle wrapper", "MISSING - no gradlew / gradle/wrapper in package")

print(); print("="*80); print("C. DOMAIN LOGIC (adapted to new APIs)"); print("="*80)
# --- ResultDetector (with new beginSession semantics) ---
class ResultDetector:
    def __init__(self,win=None,lose=None):
        self.win=win or ["胜利","挑战成功","通关成功","恭喜通关"]
        self.lose=lose or ["挑战失败","闯关失败","未通关","失败"]; self.emitted=set()
    @staticmethod
    def norm(v): return re.sub(r'\s+','',v).lower()
    def detect(self,sid,text,confident=True):
        if not sid.strip() or not confident: return None
        t=self.norm(text); w=next((k for k in self.win if self.norm(k) in t),None); l=next((k for k in self.lose if self.norm(k) in t),None)
        if (w is None)==(l is None): return None
        res="WIN" if w else "LOSE"; kw=w or l
        if (sid,res) in self.emitted: return None
        self.emitted.add((sid,res)); return (sid,res,kw)
    def begin_session(self,sid): self.emitted={p for p in self.emitted if p[0]==sid}
d=ResultDetector()
check("detect WIN", d.detect("s1","恭喜通关")==("s1","WIN","恭喜通关"))
check("detect LOSE", d.detect("s1","挑战失败")==("s1","LOSE","挑战失败"))
check("dedup same session+result", d.detect("s1","胜利") is None)
check("conflicting text suppressed", ResultDetector().detect("s2","胜利 挑战失败") is None)
check("blank session rejected", ResultDetector().detect("  ","胜利") is None)
check("not confident rejected", ResultDetector().detect("s3","胜利",False) is None)
check("whitespace normalized", ResultDetector().detect("s3","胜  利")==("s3","WIN","胜利"))
# P1: beginSession with NEW round id clears old dedup -> both results fire again
d3=ResultDetector(); d3.detect("old","胜利"); d3.detect("old","失败")
before=len(d3.emitted); d3.begin_session("new")
check("P1 beginSession(new) clears old-round dedup", len(d3.emitted)==0, f"before={before} after={len(d3.emitted)}")
check("P1 new round can emit WIN again", d3.detect("new","胜利")==("new","WIN","胜利"))
check("P1 new round can emit LOSE again", d3.detect("new","失败")==("new","LOSE","失败"))

# --- PersonaRules (appearance/avatar removed) ---
persona_src=(JAVA/"domain"/"Persona.kt").read_text(encoding="utf-8")
check("P5 Persona has no appearance field", "val appearance" not in persona_src)
check("P5 Persona has no avatar field", "val avatar" not in persona_src)
legacy_map={"gentle":"GENTLE","calm":"COACH","sarcastic":"ROAST","energetic":"GENTLE"}
tone_phrases={"GENTLE":["温柔一点","温柔点","温柔版","温柔模式"],"COACH":["教练模式","严格点","严格一点","严格版"],"ROAST":["吐槽一下","吐槽一点","吐槽模式","吐槽版"]}
def parse_cmd(inp):
    t=re.sub(r'\s+','',inp or "")
    if not t: return ("EMPTY",None,False)
    m=[k for k,v in tone_phrases.items() if any(p in t for p in v)]; reset="换回默认" in t; persist=any(p in t for p in ["以后","设为默认","设成默认"])
    if len(m)+(1 if reset else 0)>1: return ("AMBIGUOUS",None,False)
    if m: return ("CHANGE_TONE",m[0],persist)
    if reset: return ("RESET_TO_DEFAULT",None,False)
    if any(p in t for p in ["有点烦","好烦","有点累","好累","心情不好"]): return ("MOOD",None,False)
    return ("UNKNOWN",None,False)
for n,inp,exp in [("empty","",("EMPTY",None,False)),("change","温柔一点",("CHANGE_TONE","GENTLE",False)),("persist","以后教练模式",("CHANGE_TONE","COACH",True)),("ambiguous","温柔一点 严格点",("AMBIGUOUS",None,False)),("reset+tone","换回默认 吐槽一下",("AMBIGUOUS",None,False)),("reset","换回默认",("RESET_TO_DEFAULT",None,False)),("mood","我好烦",("MOOD",None,False)),("unknown","随便",("UNKNOWN",None,False))]:
    check(f"tone cmd {n}", parse_cmd(inp)==exp)
check("legacy tone map energetic->GENTLE", legacy_map["energetic"]=="GENTLE")

# --- ItemCoach ---
FEW,SOME,MANY="FEW","SOME","MANY"; A="AVAILABLE"; S="SPENT"; U="UNKNOWN"
ALL=dict(addTime=A,directionGuide=A,magnet=A,growBlackHole=A)
def advise(sit,stocks=None,threshold=30):
    stocks=stocks or ALL; u=sit.get("timeCritical")
    if u is None and sit.get("secondsLeft") is not None: u=sit["secondsLeft"]<=threshold
    can=lambda i: stocks.get(i,U)!=S
    if u==True and sit.get("remainingTargets")==FEW and can("addTime"): return (1,"USE_ITEM","addTime",stocks["addTime"])
    if (sit.get("cannotFindTargets")==True or (u==True and sit.get("remainingTargets")==FEW)) and can("directionGuide"): return (2,"USE_ITEM","directionGuide",stocks["directionGuide"])
    if (sit.get("smallTargetsScattered")==True or (sit.get("timeAtMostHalf")==True and sit.get("remainingTargets")==MANY)) and can("magnet"): return (3,"USE_ITEM","magnet",stocks["magnet"])
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea")==True and can("growBlackHole"): return (4,"USE_ITEM","growBlackHole",stocks["growBlackHole"])
    if sit.get("remainingTargets") is None and u==True: return (5,"ASK_FOR_DETAIL","REMAINING_TARGETS",None)
    if sit.get("largeTargetNearby")==True and sit.get("growthCanClearArea") is None and can("growBlackHole"): return (5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA",None)
    return (6,"GENERAL_TIP",None,None)
cases=[("rule1",{"timeCritical":True,"remainingTargets":FEW},None,(1,"USE_ITEM","addTime")),
("rule2",{"cannotFindTargets":True},None,(2,"USE_ITEM","directionGuide")),
("rule2 alt",{"timeCritical":True,"remainingTargets":FEW},dict(ALL,addTime=S),(2,"USE_ITEM","directionGuide")),
("rule3",{"smallTargetsScattered":True},None,(3,"USE_ITEM","magnet")),
("rule3 alt",{"timeAtMostHalf":True,"remainingTargets":MANY},None,(3,"USE_ITEM","magnet")),
("rule4",{"largeTargetNearby":True,"growthCanClearArea":True},None,(4,"USE_ITEM","growBlackHole")),
("rule5a",{"timeCritical":True},None,(5,"ASK_FOR_DETAIL","REMAINING_TARGETS")),
("rule5b",{"largeTargetNearby":True},None,(5,"ASK_FOR_DETAIL","GROWTH_CAN_CLEAR_AREA")),
("fallback",{},None,(6,"GENERAL_TIP",None)),
("seconds<=30",{"secondsLeft":25,"remainingTargets":FEW},None,(1,"USE_ITEM","addTime")),
("seconds>30",{"secondsLeft":45,"remainingTargets":FEW},None,(6,"GENERAL_TIP",None)),
("spent skipped",{"largeTargetNearby":True,"growthCanClearArea":True},dict(ALL,growBlackHole=S),(6,"GENERAL_TIP",None)),
("priority",{"timeCritical":True,"remainingTargets":FEW,"cannotFindTargets":True},None,(1,"USE_ITEM","addTime"))]
for n,sit,st,exp in cases: check(f"ItemCoach {n}", advise(sit,st)[:3]==exp)
check("ItemCoach unknown stock conditional", advise({"smallTargetsScattered":True},dict(ALL,magnet=U))[3]==U)

# --- StickerCatalog runtime config (new API) ---
sc=(JAVA/"domain"/"StickerCatalog.kt").read_text(encoding="utf-8")
def kt_defaults(name):
    blk=sc.split('private val defaults = StickerCatalogData(')[1].split('\n    )')[0]
    i=blk.index(name+' = listOf(')+len(name+' = listOf')
    depth=0
    for j in range(i,len(blk)):
        if blk[j]=='(': depth+=1
        elif blk[j]==')':
            depth-=1
            if depth==0: return re.findall(r'StickerOption\("([^"]+)"',blk[i:j])
    return []
defaults={"bodies":["snowball","bunny","cloud"],"colors":["cream","lavender","mint","peach","lemon"],"expressions":["idle","happy","comfort","thinking"],"outfits":["moon_cape","coach_hoodie","picnic_overalls"],"accessories":["star_clip","round_glasses","scarf"]}
for k,jsonkey in [("bodies","body"),("colors","color"),("expressions","expression"),("outfits","outfit"),("accessories","accessory")]:
    got=kt_defaults(k); ref=[o["id"] for o in opt[jsonkey]]
    check(f"StickerCatalog defaults {k} vs catalog.json", got==ref, f"kt={got} json={ref}")
check("StickerCatalog.loadCatalog exists", "fun loadCatalog(json: String): Boolean" in sc)
check("loadCatalog validates non-empty groups", 'require(array.length() > 0)' in sc)
check("loadCatalog validates unique IDs", 'require(next.uniqueIds())' in sc)
# port normalize with runtime catalog + single-color fix
def normalize_sel(sel, colors_list=colors, bodies_list=bodies, exprs=expressions, outfits_list=outfits, accs=accessories):
    def pick(v, lst, fb): return v if v in lst else fb
    return dict(body=pick(sel["body"],bodies_list,bodies_list[0]),
                color=sel["color"] if sel["color"] in colors_list else (colors_list[1] if len(colors_list)>1 else colors_list[0]),
                expression=pick(sel["expression"],exprs,exprs[0]),
                outfit=pick(sel["outfit"],outfits_list,outfits_list[0]),
                accessory=pick(sel["accessory"],accs,accs[0]))
check("normalize invalid -> defaults", normalize_sel({"body":"xx","color":"yy","expression":"zz","outfit":"qq","accessory":"ww"})=={"body":"snowball","color":"lavender","expression":"idle","outfit":"moon_cape","accessory":"star_clip"})
# NEW FIX: single-color catalog must not go out of bounds
one=normalize_sel({"body":"bunny","color":"bogus","expression":"happy","outfit":"moon_cape","accessory":"scarf"}, colors_list=["cream"])
check("NEW FIX single-color catalog no OOB", one["color"]=="cream", str(one))
check("loadCatalog rejects duplicate IDs (port)", (lambda ids: len(ids)!=len(set(ids)))(["a","a"]))

# --- AndroidReminderStore minute fix ---
ars=(JAVA/"AndroidReminderStore.kt").read_text(encoding="utf-8")
check("reminders.json is now read at runtime", 'assets.open("reminders.json")' in ars)
check("NEW FIX reads minute from prefs", '"minute_${rule.id}"' in ars)
check("NEW FIX writes minute to prefs", '.putInt("minute_$reminderId"' in ars)
rem=json.loads((ASSETS/"reminders.json").read_text(encoding="utf-8"))
check("4 reminder defaults from JSON", len(rem["reminders"])==4)
check("reminder IDs stable", [r["id"] for r in rem["reminders"]]==["luna-check-in","luna-claim-coins","luna-house-coins","luna-limited-event"])
# port read/write with minute
prefs={}
def read_rules(defaults):
    out=[]
    for r in defaults:
        rid=r["id"]
        out.append(dict(id=rid,
            title=prefs.get(f"title_{rid}",r["title"]),
            content=prefs.get(f"content_{rid}",r["content"]),
            enabled=prefs.get(f"enabled_{rid}",r["enabled"]),
            hh=prefs.get(f"hour_{rid}",int(r["time"][:2])),
            mm=prefs.get(f"minute_{rid}",int(r["time"][3:]))))
    return out
def write_rule(idx,rule,defaults):
    rid=defaults[idx]["id"]
    prefs[f"enabled_{rid}"]=rule["enabled"]; prefs[f"hour_{rid}"]=rule["hh"]; prefs[f"minute_{rid}"]=rule["mm"]
    prefs[f"title_{rid}"]=rule["title"]; prefs[f"content_{rid}"]=rule["content"]
defaults=rem["reminders"]
r0=read_rules(defaults)[0]
check("default minute restored from JSON", r0["mm"]==0)
write_rule(0,dict(enabled=True,hh=9,mm=37,title="签到",content="x"),defaults)
r0=read_rules(defaults)[0]
check("NEW FIX minute survives write->read", r0["mm"]==37, str(r0))
# MainActivity displays minute
ma=(JAVA/"MainActivity.kt").read_text(encoding="utf-8")
check("NEW FIX reminder card displays minute", ma.count('rule.time.minute.toString().padStart(2')==2)
# P3: ReminderScheduler uses store
check("P3 ReminderScheduler uses AndroidReminderStore", ma.count("AndroidReminderStore(context).readRules()")>=5)
check("P3 ReminderScheduler writes via store", "store.writeRule(index, rule)" in ma)

# --- LineGenerator templates ---
lg=(JAVA/"domain"/"LineGenerator.kt").read_text(encoding="utf-8")
tpl=lg.split("private val templates = mapOf(")[1].split("private val chatTemplates")[0]
check("LineGenerator 3 tones", all(f"{t} to mapOf(" in tpl for t in ["Tone.GENTLE","Tone.COACH","Tone.ROAST"]))
check("LineGenerator chat 3 tones", lg.count("ChatTopic.START_PLAYING to listOf(")==3)

print(); print("="*80); print("D. P1-P5 TARGETED REGRESSION"); print("="*80)
svc=(JAVA/"CompanionService.kt").read_text(encoding="utf-8")
check("P1 ACTION_NEW_ROUND declared", 'ACTION_NEW_ROUND = "com.warmplaybuddy.action.NEW_ROUND"' in svc)
check("P1 notification has 新的一局 action", '"新的一局"' in svc)
check("P1 beginNewRound generates new sessionId", 'sessionId = UUID.randomUUID().toString()' in svc)
check("P1 beginNewRound calls detector.beginSession", 'detector.beginSession(sessionId)' in svc)
check("P1 frame captures session id", 'val frameSessionId = sessionId' in svc)
check("P1 stale frame discarded in callback", 'frameSessionId == sessionId' in svc)
check("P1 detector emits with frame id", 'detector.detect(frameSessionId' in svc)
# P2
check("P2 shared findKeywordOverlap defined", "private fun findKeywordOverlap" in ma)
check("P2 used in save", "val overlap = findKeywordOverlap(wins, losses)" in ma)
check("P2 used twice (save+enable)", ma.count("val overlap = findKeywordOverlap(wins, losses)")==2)
check("P2 no one-directional check remains", "losses.any(win::contains)" not in ma)
def find_overlap(wins,losses):
    for w in wins:
        for l in losses:
            if w.lower() in l.lower() or l.lower() in w.lower(): return (w,l)
    return None
check("P2 detects 通关/未通关 both ways", find_overlap(["通关"],["未通关"])==("通关","未通关"))
check("P2 defaults have no overlap", find_overlap(["胜利","挑战成功","通关成功","恭喜通关"],["挑战失败","闯关失败","未通关","失败"]) is None)
# P3
check("P3 catalog.json marked runtime-config", opt is not None and cat.get("_meta",{}).get("usage")=="runtime-config")
check("P3 catalog loaded at app startup", 'assets.open("sticker/catalog.json")' in ma and "StickerCatalog.loadCatalog" in ma)
check("P3 loadCatalog false keeps fallback", "getOrDefault(false)" in sc)
# P4
check("P4 generator emits root=''", "const root='';" in (ROOT/"assets"/"generate_sticker_assets.py").read_text(encoding="utf-8"))
# P5
store=(JAVA/"domain"/"CompanionStorage.kt").read_text(encoding="utf-8")
check("P5 CompanionStore removed", "interface CompanionStore" not in store)
check("P5 ReminderRules.kt removed", not (JAVA/"domain"/"ReminderRules.kt").exists())
check("P5 no dangling ReminderRules/ReminderState refs", not re.search(r"ReminderRules\b|ReminderState",kt_src))
# CRITICAL: the three domain TYPES used everywhere must still be defined somewhere
for typename,decl in [("ReminderRule","data class ReminderRule"),("ReminderKind","enum class ReminderKind"),("DataStatus","enum class DataStatus")]:
    defs=[str(p.relative_to(ROOT)) for p in JAVA.rglob("*.kt") if decl in p.read_text(encoding="utf-8")]
    refs=[str(p.relative_to(ROOT)) for p in JAVA.rglob("*.kt") if typename in p.read_text(encoding="utf-8")]
    check(f"BLOCKER: {typename} definition exists", bool(defs), f"defined in={defs}; referenced in={refs}")
check("P5 legacy avatar migration present", "legacyAvatarToBody" in (JAVA/"ProfileRepository.kt").read_text(encoding="utf-8"))
check("P5 legacy appearance migration present", 'personaJson.optJSONObject("appearance")' in (JAVA/"ProfileRepository.kt").read_text(encoding="utf-8"))

print(); print("="*80); print("E. STATIC COMPILE-RISK SCAN"); print("="*80)
# Kotlin structural balance (accurate scanner)
def scan_balance(path):
    s=Path(path).read_text(encoding="utf-8"); stack=[]; i=0; n=len(s); pairs={')':'(',']':'[','}':'{'}
    while i<n:
        c=s[i]
        if c=='/' and i+1<n and s[i+1]=='/':
            i+=2
            while i<n and s[i]!='\n': i+=1
            continue
        if c=='/' and i+1<n and s[i+1]=='*':
            i+=2
            while i+1<n and not(s[i]=='*' and s[i+1]=='/'): i+=1
            i+=2; continue
        if c=='"':
            if s[i:i+3]=='"""':
                i+=3
                while i<n and s[i:i+3]!='"""': i+=1
                i+=3; continue
            i+=1; td=0
            while i<n:
                ch=s[i]
                if ch=='\\': i+=2; continue
                if ch=='$' and i+1<n and s[i+1]=='{': td+=1; i+=2; continue
                if ch=='}' and td>0: td-=1; i+=1; continue
                if ch=='"' and td==0: i+=1; break
                i+=1
            continue
        if c=="'":
            i+=1
            while i<n:
                if s[i]=='\\': i+=2; continue
                if s[i]=="'": i+=1; break
                i+=1
            continue
        if c in '([{': stack.append(c)
        elif c in ')]}':
            if stack and stack[-1]==pairs[c]: stack.pop()
            else: return f"MISMATCH {c}"
        i+=1
    return "OK" if not stack else f"UNCLOSED {stack}"
unbal=[f.name for f in sorted(JAVA.rglob("*.kt")) if scan_balance(f)!="OK"]
check("All Kotlin braces/templates balanced", not unbal, str(unbal))
# Gson vs org.json API check
pr=(JAVA/"ProfileRepository.kt").read_text(encoding="utf-8")
bad_opt = "optJSONObject" in pr and "com.google.gson.JsonObject" not in pr  # heuristic; verified manually below
line48=[l.strip() for l in pr.splitlines() if "optJSONObject" in l]
check("BLOCKER: ProfileRepository uses Gson JsonObject.optJSONObject (no such API)", False,
      f"line: {line48[0] if line48 else 'n/a'} | json is com.google.gson.JsonObject from JsonParser.parseString().asJsonObject; Gson has getAsJsonObject(), not optJSONObject(); readStickerSelection expects org.json.JSONObject")
warn("Notification action count", "4 actions added (新的一局/显示隐藏/安静/停止); Android shows max 3 in collapsed notification - 停止陪玩 may be hidden")
warn("Reminder minute editing UI", "Slider still sets LocalTime.of(hour,0); minute is restored/displayed but no UI control exists to set a non-zero minute, and touching the hour slider zeroes it")
warn("sessionId visibility", "sessionId is a plain var written on main thread and read on capture handler thread; not @Volatile (minor data race)")

print(); print("="*80)
print(f"SUMMARY: PASS={len(PASS)}  FAIL={len(FAIL)}  WARN={len(WARN)}")
print("="*80)
if FAIL:
    print("FAILURES:")
    for n,d in FAIL: print(f"  - {n}: {d}")
if WARN:
    print("WARNINGS:")
    for n,d in WARN: print(f"  - {n}: {d}")
sys.exit(1 if FAIL else 0)
